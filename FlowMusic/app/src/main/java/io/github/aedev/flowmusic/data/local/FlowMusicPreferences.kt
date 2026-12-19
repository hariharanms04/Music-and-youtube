package io.github.aedev.flowmusic.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flowmusic.player.stream.AudioQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "flow_music_preferences")

enum class AppThemeMode(val displayName: String) {
    SPOTIFY_DARK("Spotify Charcoal"),
    FLOW_DARK("Flow Dark"),
    AMOLED_BLACK("AMOLED Black"),
    EMERALD_DARK("Emerald Night"),
    OCEAN_DARK("Ocean Deep"),
    LIGHT("Light"),
}

data class PersistedQueueState(
    val tracksJson: String = "",
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val playingFrom: String = "",
)

@Singleton
class FlowMusicPreferences
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private object Keys {
            val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
            val ENDLESS_RADIO = booleanPreferencesKey("endless_radio")
            val LOUDNESS_NORMALIZATION = booleanPreferencesKey("loudness_normalization")
            val AUDIO_OFFLOAD = booleanPreferencesKey("audio_offload")
            val DYNAMIC_PLAYER_THEME = booleanPreferencesKey("dynamic_player_theme")
            val THEME_MODE = stringPreferencesKey("theme_mode")
            val LYRICS_OFFSET_MS = longPreferencesKey("lyrics_offset_ms")
            val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
            val QUEUE_JSON = stringPreferencesKey("queue_json")
            val QUEUE_INDEX = intPreferencesKey("queue_index")
            val QUEUE_POS_MS = longPreferencesKey("queue_pos_ms")
            val PLAYING_FROM = stringPreferencesKey("playing_from")
        }

        val audioQuality: Flow<AudioQuality> =
            context.dataStore.data.map { prefs ->
                runCatching { AudioQuality.valueOf(prefs[Keys.AUDIO_QUALITY] ?: AudioQuality.AUTO.name) }
                    .getOrDefault(AudioQuality.AUTO)
            }

        val endlessRadio: Flow<Boolean> = context.dataStore.data.map { it[Keys.ENDLESS_RADIO] ?: true }
        val loudnessNormalization: Flow<Boolean> = context.dataStore.data.map { it[Keys.LOUDNESS_NORMALIZATION] ?: true }
        val audioOffload: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUDIO_OFFLOAD] ?: false }
        val dynamicPlayerTheme: Flow<Boolean> = context.dataStore.data.map { it[Keys.DYNAMIC_PLAYER_THEME] ?: true }

        val themeMode: Flow<AppThemeMode> =
            context.dataStore.data.map { prefs ->
                runCatching { AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.SPOTIFY_DARK.name) }
                    .getOrDefault(AppThemeMode.SPOTIFY_DARK)
            }

        val lyricsOffsetMs: Flow<Long> = context.dataStore.data.map { it[Keys.LYRICS_OFFSET_MS] ?: 0L }
        val playbackSpeed: Flow<Float> = context.dataStore.data.map { it[Keys.PLAYBACK_SPEED] ?: 1f }

        val persistedQueue: Flow<PersistedQueueState> =
            context.dataStore.data.map { prefs ->
                PersistedQueueState(
                    tracksJson = prefs[Keys.QUEUE_JSON].orEmpty(),
                    currentIndex = prefs[Keys.QUEUE_INDEX] ?: 0,
                    positionMs = prefs[Keys.QUEUE_POS_MS] ?: 0L,
                    playingFrom = prefs[Keys.PLAYING_FROM].orEmpty(),
                )
            }

        suspend fun setAudioQuality(quality: AudioQuality) {
            context.dataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
        }

        suspend fun setEndlessRadio(enabled: Boolean) {
            context.dataStore.edit { it[Keys.ENDLESS_RADIO] = enabled }
        }

        suspend fun setLoudnessNormalization(enabled: Boolean) {
            context.dataStore.edit { it[Keys.LOUDNESS_NORMALIZATION] = enabled }
        }

        suspend fun setAudioOffload(enabled: Boolean) {
            context.dataStore.edit { it[Keys.AUDIO_OFFLOAD] = enabled }
        }

        suspend fun setDynamicPlayerTheme(enabled: Boolean) {
            context.dataStore.edit { it[Keys.DYNAMIC_PLAYER_THEME] = enabled }
        }

        suspend fun setThemeMode(mode: AppThemeMode) {
            context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
        }

        suspend fun setLyricsOffsetMs(offsetMs: Long) {
            context.dataStore.edit { it[Keys.LYRICS_OFFSET_MS] = offsetMs }
        }

        suspend fun setPlaybackSpeed(speed: Float) {
            context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
        }

        suspend fun saveQueue(
            tracksJson: String,
            currentIndex: Int,
            positionMs: Long,
            playingFrom: String,
        ) {
            context.dataStore.edit { prefs ->
                prefs[Keys.QUEUE_JSON] = tracksJson
                prefs[Keys.QUEUE_INDEX] = currentIndex
                prefs[Keys.QUEUE_POS_MS] = positionMs
                prefs[Keys.PLAYING_FROM] = playingFrom
            }
        }
    }
