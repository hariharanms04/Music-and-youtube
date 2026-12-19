package io.github.aedev.raivotube.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.raivotube.data.model.SponsorBlockCategories
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.raivoTubeDataStore: DataStore<Preferences> by preferencesDataStore(name = "raivo_tube_prefs")

enum class SponsorBlockAction {
    SKIP,
    MUTE,
    SKIP_BUTTON,
    IGNORE,
    DISABLED,
}

enum class ThemeMode(val label: String) {
    DARK("YouTube Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Light"),
    SYSTEM("Follow System"),
}

@Singleton
class RaivoTubePreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("sponsor_block_enabled")
        val RYD_ENABLED = booleanPreferencesKey("ryd_enabled")
        val AUTO_PIP_ENABLED = booleanPreferencesKey("auto_pip_enabled")
        val BACKGROUND_PLAY_ENABLED = booleanPreferencesKey("background_play_enabled")
        val CAPTIONS_ENABLED = booleanPreferencesKey("captions_enabled")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
    }

    val themeMode: Flow<ThemeMode> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } } ?: ThemeMode.DARK
    }

    val preferredQuality: Flow<VideoQualityOption> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.PREFERRED_QUALITY]?.let { name -> VideoQualityOption.entries.firstOrNull { it.name == name } }
            ?: VideoQualityOption.AUTO
    }

    val sponsorBlockEnabled: Flow<Boolean> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.SPONSOR_BLOCK_ENABLED] ?: true
    }

    val rydEnabled: Flow<Boolean> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.RYD_ENABLED] ?: true
    }

    val autoPipEnabled: Flow<Boolean> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.AUTO_PIP_ENABLED] ?: true
    }

    val backgroundPlayEnabled: Flow<Boolean> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.BACKGROUND_PLAY_ENABLED] ?: true
    }

    val captionsEnabledByDefault: Flow<Boolean> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.CAPTIONS_ENABLED] ?: false
    }

    val playbackSpeed: Flow<Float> = context.raivoTubeDataStore.data.map { prefs ->
        (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.25f, 3.0f)
    }

    val autoplayNext: Flow<Boolean> = context.raivoTubeDataStore.data.map { prefs ->
        prefs[Keys.AUTOPLAY_NEXT] ?: true
    }

    fun sponsorBlockAction(category: String): Flow<SponsorBlockAction> {
        val key = stringPreferencesKey("sb_action_$category")
        return context.raivoTubeDataStore.data.map { prefs ->
            prefs[key]?.let { name -> SponsorBlockAction.entries.firstOrNull { it.name == name } }
                ?: SponsorBlockCategories.defaultAction(category)
        }
    }

    val sponsorBlockActionsMap: Flow<Map<String, SponsorBlockAction>> = context.raivoTubeDataStore.data.map { prefs ->
        SponsorBlockCategories.all.associateWith { category ->
            val key = stringPreferencesKey("sb_action_$category")
            prefs[key]?.let { name -> SponsorBlockAction.entries.firstOrNull { it.name == name } }
                ?: SponsorBlockCategories.defaultAction(category)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.raivoTubeDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPreferredQuality(quality: VideoQualityOption) {
        context.raivoTubeDataStore.edit { it[Keys.PREFERRED_QUALITY] = quality.name }
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.raivoTubeDataStore.edit { it[Keys.SPONSOR_BLOCK_ENABLED] = enabled }
    }

    suspend fun setRydEnabled(enabled: Boolean) {
        context.raivoTubeDataStore.edit { it[Keys.RYD_ENABLED] = enabled }
    }

    suspend fun setAutoPipEnabled(enabled: Boolean) {
        context.raivoTubeDataStore.edit { it[Keys.AUTO_PIP_ENABLED] = enabled }
    }

    suspend fun setBackgroundPlayEnabled(enabled: Boolean) {
        context.raivoTubeDataStore.edit { it[Keys.BACKGROUND_PLAY_ENABLED] = enabled }
    }

    suspend fun setCaptionsEnabledByDefault(enabled: Boolean) {
        context.raivoTubeDataStore.edit { it[Keys.CAPTIONS_ENABLED] = enabled }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.raivoTubeDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    }

    suspend fun setAutoplayNext(enabled: Boolean) {
        context.raivoTubeDataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    suspend fun setSponsorBlockAction(category: String, action: SponsorBlockAction) {
        val key = stringPreferencesKey("sb_action_$category")
        context.raivoTubeDataStore.edit { it[key] = action.name }
    }
}
