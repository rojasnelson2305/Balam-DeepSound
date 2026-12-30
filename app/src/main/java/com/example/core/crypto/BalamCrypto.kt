package com.example.core.crypto

import com.example.core.util.FormatUtils.toHexString
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordOrCorruptedException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

data class CryptoParams(
    val salt: ByteArray,
    val iv: ByteArray,
    val iterations: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CryptoParams) return false
        return iterations == other.iterations &&
            salt.contentEquals(other.salt) &&
            iv.contentEquals(other.iv)
    }

    override fun hashCode(): Int {
        var result = salt.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + iterations
        return result
    }
}

object BalamCrypto {
    const val SALT_SIZE_BYTES = 16
    const val IV_SIZE_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    const val DEFAULT_PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val BUFFER_SIZE = 64 * 1024

    private val secureRandom = SecureRandom()

    fun generateParams(iterations: Int = DEFAULT_PBKDF2_ITERATIONS): CryptoParams {
        val salt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        return CryptoParams(salt = salt, iv = iv, iterations = iterations)
    }

    fun deriveKeyBytes(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun encryptFileToFile(
        inputFile: File,
        outputFile: File,
        password: CharArray,
        params: CryptoParams,
        onProgress: (Float) -> Unit = {},
    ) {
        val keyBytes = deriveKeyBytes(password, params.salt, params.iterations)
        try {
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, params.iv))

            val total = inputFile.length().coerceAtLeast(1L)
            var processed = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            FileInputStream(inputFile).use { input ->
                FileOutputStream(outputFile).use { fileOut ->
                    CipherOutputStream(fileOut, cipher).use { cipherOut ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            cipherOut.write(buffer, 0, read)
                            processed += read
                            onProgress((processed.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                        cipherOut.flush()
                    }
                }
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decryptFileToFile(
        inputFile: File,
        outputFile: File,
        password: CharArray,
        params: CryptoParams,
        onProgress: (Float) -> Unit = {},
    ) {
        val keyBytes = deriveKeyBytes(password, params.salt, params.iterations)
        try {
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, params.iv))

            val total = inputFile.length().coerceAtLeast(1L)
            var processed = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            try {
                FileInputStream(inputFile).use { fileIn ->
                    CipherInputStream(fileIn, cipher).use { cipherIn ->
                        FileOutputStream(outputFile).use { out ->
                            while (true) {
                                val read = cipherIn.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                                processed += read
                                onProgress((processed.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                            out.flush()
                        }
                    }
                }
            } catch (e: Exception) {
                outputFile.delete()
                if (e is AEADBadTagException || e.cause is AEADBadTagException) {
                    throw WrongPasswordOrCorruptedException(
                        "Contraseña incorrecta o el contenedor de audio está dañado.",
                        e,
                    )
                }
                throw WrongPasswordOrCorruptedException(
                    "No se pudo verificar el cifrado AES-256-GCM. Comprueba la contraseña.",
                    e,
                )
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    fun sha256(bytes: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(bytes)
    }

    fun sha256File(file: File): ByteArray {
        FileInputStream(file).use { return sha256Stream(it) }
    }

    fun sha256FileHex(file: File): String = sha256File(file).toHexString()

    fun sha256Stream(input: InputStream): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest()
    }
}
