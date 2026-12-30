package com.example.core.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val decimalOne = DecimalFormat("0.0")
    private val decimalTwo = DecimalFormat("0.00")

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${decimalOne.format(bytes / 1024.0)} KB"
            bytes < 1024L * 1024L * 1024L -> "${decimalTwo.format(bytes / (1024.0 * 1024.0))} MB"
            else -> "${decimalTwo.format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDateTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.forLanguageTag("es"))
        return sdf.format(Date(timestampMs))
    }

    fun formatSampleRate(sampleRateHz: Int): String {
        return when {
            sampleRateHz == 44100 -> "44.1 kHz"
            sampleRateHz % 1000 == 0 -> "${sampleRateHz / 1000} kHz"
            else -> "${decimalOne.format(sampleRateHz / 1000.0)} kHz"
        }
    }

    fun formatBitrateKbps(byteRate: Int): String {
        if (byteRate <= 0) return "—"
        val kbps = (byteRate.toLong() * 8L) / 1000L
        return "$kbps kbps"
    }

    fun channelsLabel(channels: Int): String = when (channels) {
        1 -> "Mono"
        2 -> "Estéreo"
        else -> "$channels ch"
    }

    fun extractExtension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot in 1 until name.lastIndex) {
            name.substring(dot + 1).lowercase(Locale.ROOT)
        } else {
            ""
        }
    }

    fun stripExtension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    fun sanitizeRelativePath(rawPath: String): String {
        val normalized = rawPath.replace('\\', '/').trim()
        val parts = normalized.split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .map { segment ->
                segment.replace(Regex("[\\u0000-\\u001F:*?\"<>|]"), "_")
            }
        return if (parts.isEmpty()) "archivo_oculto" else parts.joinToString("/")
    }

    fun shortHash(hex: String, count: Int = 12): String {
        if (hex.length <= count) return hex
        return "${hex.take(count / 2)}…${hex.takeLast(count / 2)}"
    }

    fun ByteArray.toHexString(): String {
        val chars = CharArray(this.size * 2)
        val hexChars = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hexChars[v ushr 4]
            chars[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(chars)
    }
}
