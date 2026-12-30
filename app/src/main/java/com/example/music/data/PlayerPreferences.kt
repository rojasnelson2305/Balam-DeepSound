package com.example.music.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.music.theme.PlayerThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playerDataStore: DataStore<Preferences> by preferencesDataStore(name = "balam_player_prefs")

enum class VisualizerStyle(val displayName: String) {
    SPECTRUM_BARS("Barras de espectro"),
    WAVEFORM("Ondas de audio"),
    CIRCULAR("Espectro circular"),
    FREQUENCY_LINES("Líneas de frecuencia"),
}

enum class RepeatModeOption(val displayName: String) {
    OFF("Sin repetir"),
    ONE("Repetir canción"),
    ALL("Repetir lista"),
}

enum class EqPreset(val displayName: String, val bandLevelsMb: List<Int>) {
    NORMAL("Normal", listOf(0, 0, 0, 0, 0)),
    ROCK("Rock", listOf(400, 200, -100, 300, 450)),
    POP("Pop", listOf(-100, 250, 400, 200, -50)),
    CLASSICA("Clásica", listOf(350, 200, -100, 250, 350)),
    JAZZ("Jazz", listOf(300, 150, -150, 200, 300)),
    ELECTRONICA("Electrónica", listOf(500, 300, 0, 250, 450)),
    BASS_BOOST("Graves intensos", listOf(700, 450, 100, 0, 0)),
    CUSTOM("Personalizado", listOf(0, 0, 0, 0, 0)),
}

data class PlayerSettingsData(
    val themePreset: PlayerThemePreset = PlayerThemePreset.MORADO_NOCTURNO,
    val customAccentArgb: Int? = null,
    val visualizerEnabled: Boolean = false,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.SPECTRUM_BARS,
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.NORMAL,
    val eqCustomBandsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val sleepTimerEndEpochMs: Long = 0L,
    val lastTrackUri: String? = null,
    val lastPositionMs: Long = 0L,
    val lastPlaylistId: Long? = null,
    val lastQueueUris: List<String> = emptyList(),
)

class PlayerPreferences(private val context: Context) {
    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val CUSTOM_ACCENT = intPreferencesKey("custom_accent_argb")
        val USE_CUSTOM_ACCENT = booleanPreferencesKey("use_custom_accent")
        val VISUALIZER_ENABLED = booleanPreferencesKey("visualizer_enabled")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS_CSV = stringPreferencesKey("eq_bands_csv")
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT = stringPreferencesKey("repeat_mode")
        val SLEEP_TIMER_END = longPreferencesKey("sleep_timer_end_ms")
        val LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_PLAYLIST_ID = longPreferencesKey("last_playlist_id")
        val LAST_QUEUE_URIS = stringPreferencesKey("last_queue_uris")
    }

    val settings: Flow<PlayerSettingsData> = context.playerDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_PRESET]
            ?.let { runCatching { PlayerThemePreset.valueOf(it) }.getOrNull() }
            ?: PlayerThemePreset.MORADO_NOCTURNO
        val customAccent = if (prefs[Keys.USE_CUSTOM_ACCENT] == true) prefs[Keys.CUSTOM_ACCENT] else null
        val visStyle = prefs[Keys.VISUALIZER_STYLE]
            ?.let { runCatching { VisualizerStyle.valueOf(it) }.getOrNull() }
            ?: VisualizerStyle.SPECTRUM_BARS
        val eqPreset = prefs[Keys.EQ_PRESET]
            ?.let { runCatching { EqPreset.valueOf(it) }.getOrNull() }
            ?: EqPreset.NORMAL
        val eqBands = prefs[Keys.EQ_BANDS_CSV]
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 5 }
            ?: eqPreset.bandLevelsMb
        val repeat = prefs[Keys.REPEAT]
            ?.let { runCatching { RepeatModeOption.valueOf(it) }.getOrNull() }
            ?: RepeatModeOption.OFF
        val queue = prefs[Keys.LAST_QUEUE_URIS]
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?: emptyList()

        PlayerSettingsData(
            themePreset = theme,
            customAccentArgb = customAccent,
            visualizerEnabled = prefs[Keys.VISUALIZER_ENABLED] ?: false,
            visualizerStyle = visStyle,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPreset = eqPreset,
            eqCustomBandsMb = eqBands,
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            repeatMode = repeat,
            sleepTimerEndEpochMs = prefs[Keys.SLEEP_TIMER_END] ?: 0L,
            lastTrackUri = prefs[Keys.LAST_TRACK_URI],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            lastPlaylistId = prefs[Keys.LAST_PLAYLIST_ID]?.takeIf { it > 0L },
            lastQueueUris = queue,
        )
    }

    suspend fun setThemePreset(preset: PlayerThemePreset) {
        context.playerDataStore.edit {
            it[Keys.THEME_PRESET] = preset.name
            it[Keys.USE_CUSTOM_ACCENT] = false
        }
    }

    suspend fun setCustomAccent(argb: Int?) {
        context.playerDataStore.edit {
            if (argb == null) {
                it[Keys.USE_CUSTOM_ACCENT] = false
            } else {
                it[Keys.USE_CUSTOM_ACCENT] = true
                it[Keys.CUSTOM_ACCENT] = argb
            }
        }
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.VISUALIZER_ENABLED] = enabled }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.playerDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setEqualizerState(enabled: Boolean, preset: EqPreset, bandsMb: List<Int>) {
        context.playerDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET] = preset.name
            it[Keys.EQ_BANDS_CSV] = bandsMb.take(5).joinToString(",")
        }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeOption) {
        context.playerDataStore.edit { it[Keys.REPEAT] = mode.name }
    }

    suspend fun setSleepTimerEnd(endEpochMs: Long) {
        context.playerDataStore.edit { it[Keys.SLEEP_TIMER_END] = endEpochMs.coerceAtLeast(0L) }
    }

    suspend fun saveLastPlayback(
        trackUri: String,
        positionMs: Long,
        playlistId: Long?,
        queueUris: List<String>,
    ) {
        context.playerDataStore.edit {
            it[Keys.LAST_TRACK_URI] = trackUri
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            it[Keys.LAST_PLAYLIST_ID] = playlistId ?: -1L
            it[Keys.LAST_QUEUE_URIS] = queueUris.take(300).joinToString("\n")
        }
    }
}
