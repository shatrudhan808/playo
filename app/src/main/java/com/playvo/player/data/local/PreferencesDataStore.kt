package com.playvo.player.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.AndroidAutoSettings
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.LastPlaybackMode
import com.playvo.player.domain.model.PersistedPlaybackSnapshot
import com.playvo.player.domain.model.RepeatMode
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.SubtitleColorPreset
import com.playvo.player.domain.model.SubtitleEdgeStyle
import com.playvo.player.domain.model.AppThemeMode
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UiDensityMode
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.domain.model.VideoViewMode
import java.util.UUID
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.mediaXDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mediax_preferences"
)

@Singleton
class PreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val AUTO_SCAN_ON_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")
        val HIDE_SHORT_AUDIO = booleanPreferencesKey("hide_short_audio")
        val RESUME_VIDEO_POSITION = booleanPreferencesKey("resume_video_position")
        val DEFAULT_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SORT_DIRECTION = stringPreferencesKey("sort_direction")
        val VIDEO_SORT_OPTION = stringPreferencesKey("video_sort_option")
        val VIDEO_SORT_DIRECTION = stringPreferencesKey("video_sort_direction")

        // Phase 2 playback preferences
        val SEEK_INTERVAL_SEC = intPreferencesKey("seek_interval_sec")
        val BACKGROUND_VIDEO_PLAYBACK = booleanPreferencesKey("background_video_playback")
        val VIDEO_VIEW_MODE = stringPreferencesKey("video_view_mode")
        val DEFAULT_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
        val SUBTITLE_FONT_SIZE_SP = floatPreferencesKey("subtitle_font_size_sp")
        val SUBTITLE_EDGE_STYLE = stringPreferencesKey("subtitle_edge_style")
        val SUBTITLE_BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val SUBTITLE_DELAY_MS = longPreferencesKey("subtitle_delay_ms")
        val CONTROLS_AUTO_HIDE_SEC = intPreferencesKey("controls_auto_hide_sec")

        // Phase 3 video, subtitle, audio & profile preferences
        val SUBTITLE_TEXT_COLOR = stringPreferencesKey("subtitle_text_color")
        val SUBTITLE_BOTTOM_PADDING_PCT = intPreferencesKey("subtitle_bottom_padding_pct")
        val GESTURE_DOUBLE_TAP_SEEK = booleanPreferencesKey("gesture_double_tap_seek")
        val GESTURE_DOUBLE_TAP_PLAY = booleanPreferencesKey("gesture_double_tap_play")
        val GESTURE_HORIZ_SEEK = booleanPreferencesKey("gesture_horiz_seek")
        val GESTURE_VERT_BRIGHTNESS = booleanPreferencesKey("gesture_vert_brightness")
        val GESTURE_VERT_VOLUME = booleanPreferencesKey("gesture_vert_volume")
        val GESTURE_PINCH_ZOOM = booleanPreferencesKey("gesture_pinch_zoom")
        val GESTURE_LONG_PRESS_BOOST = booleanPreferencesKey("gesture_long_press_boost")
        val GESTURE_LONG_PRESS_SPEED = floatPreferencesKey("gesture_long_press_speed")
        val CROSSFADE_DURATION_SEC = intPreferencesKey("crossfade_duration_sec")
        val GAPLESS_PLAYBACK_ENABLED = booleanPreferencesKey("gapless_playback_enabled")
        val LOUDNESS_NORMALIZATION_ENABLED = booleanPreferencesKey("loudness_normalization_enabled")
        val LOUDNESS_TARGET_GAIN_MB = intPreferencesKey("loudness_target_gain_mb")
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val AUTO_PIP_ENABLED = booleanPreferencesKey("auto_pip_enabled")

        // Persisted playback snapshot
        val LAST_MEDIA_ID = stringPreferencesKey("last_media_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_SHUFFLE_ENABLED = booleanPreferencesKey("last_shuffle_enabled")
        val LAST_REPEAT_MODE = stringPreferencesKey("last_repeat_mode")
        val LAST_PLAYBACK_SPEED = floatPreferencesKey("last_playback_speed")
        val LAST_PLAYBACK_MODE = stringPreferencesKey("last_playback_mode")

        // Phase 4 AI, Vault, Discovery & Personalization preferences
        val AI_CLOUD_CONSENT_GRANTED = booleanPreferencesKey("ai_cloud_consent_granted")
        val AI_PREFERRED_MODE = stringPreferencesKey("ai_preferred_mode")
        val ACTIVITY_RECOMMENDATIONS_ENABLED = booleanPreferencesKey("activity_recommendations_enabled")
        val PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
        val PREFERRED_SUBTITLE_LANG = stringPreferencesKey("preferred_subtitle_lang")
        val AUTO_NEXT_ENABLED = booleanPreferencesKey("auto_next_enabled")
        val VAULT_AUTO_LOCK_MINUTES = intPreferencesKey("vault_auto_lock_minutes")
        val THEME_ACCENT_PRESET = stringPreferencesKey("theme_accent_preset")
        val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val FONT_SCALE_MULTIPLIER = floatPreferencesKey("font_scale_multiplier")
        val UI_DENSITY_MODE = stringPreferencesKey("ui_density_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACTIVE_PERSONALIZATION_PROFILE_ID = longPreferencesKey("active_personalization_profile_id")

        // Phase 5 Connectivity, Android Auto & Continuity preferences
        val LOCAL_DISCOVERY_CONSENT = booleanPreferencesKey("local_discovery_consent_granted")
        val AUTO_ENABLED = booleanPreferencesKey("android_auto_enabled")
        val AUTO_SHOW_RECENT = booleanPreferencesKey("android_auto_show_recent")
        val AUTO_SHOW_FAVORITES = booleanPreferencesKey("android_auto_show_favorites")
        val AUTO_SHOW_PLAYLISTS = booleanPreferencesKey("android_auto_show_playlists")
        val AUTO_SHOW_ARTWORK = booleanPreferencesKey("android_auto_show_artwork")
        val AUTO_RESUME_CONNECT = booleanPreferencesKey("android_auto_resume_connect")
        val AUTO_VOICE_SEARCH = booleanPreferencesKey("android_auto_voice_search")
        val CONTINUITY_DEVICE_ID = stringPreferencesKey("continuity_device_id")
        val CONTINUITY_DEVICE_NAME = stringPreferencesKey("continuity_device_name")
        val CONTINUITY_SYNC_POSITIONS = booleanPreferencesKey("continuity_sync_positions")
        val CONTINUITY_SYNC_PLAYLISTS = booleanPreferencesKey("continuity_sync_playlists")
        val CONTINUITY_SYNC_BOOKMARKS = booleanPreferencesKey("continuity_sync_bookmarks")
        val CONTINUITY_SYNC_NOTES = booleanPreferencesKey("continuity_sync_notes")
        val CONTINUITY_SYNC_PREFS = booleanPreferencesKey("continuity_sync_prefs")
        val CONTINUITY_CONFLICT_POLICY = stringPreferencesKey("continuity_conflict_policy")
        val CONTINUITY_WIFI_ONLY = booleanPreferencesKey("continuity_wifi_only")
        val CONTINUITY_LAST_SYNCED_MS = longPreferencesKey("continuity_last_synced_ms")
        val ALLOW_INSECURE_HTTP = booleanPreferencesKey("allow_insecure_http_streams")
        val EXCLUDED_FOLDER_PATHS = stringSetPreferencesKey("excluded_folder_paths")
        val STOP_PLAYBACK_ON_TASK_REMOVED = booleanPreferencesKey("stop_playback_on_task_removed")
        val HIDE_VOICE_NOTES_AND_RECORDINGS = booleanPreferencesKey("hide_voice_notes_and_recordings")
        val RECENT_SEARCH_QUERIES = stringPreferencesKey("recent_search_queries")
    }

    val preferencesFlow: Flow<UserPreferences> = context.mediaXDataStore.data.map { prefs ->
        val sortOptionName = prefs[Keys.SORT_OPTION] ?: SortOption.DATE_ADDED.name
        val sortDirectionName = prefs[Keys.SORT_DIRECTION] ?: SortDirection.DESCENDING.name
        val aspectName = prefs[Keys.DEFAULT_ASPECT_RATIO] ?: VideoAspectRatio.FIT.name
        val edgeStyleName = prefs[Keys.SUBTITLE_EDGE_STYLE] ?: SubtitleEdgeStyle.OUTLINE.name
        val subColorName = prefs[Keys.SUBTITLE_TEXT_COLOR] ?: SubtitleColorPreset.WHITE.name

        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            autoScanOnLaunch = prefs[Keys.AUTO_SCAN_ON_LAUNCH] ?: true,
            hideShortAudioClips = prefs[Keys.HIDE_SHORT_AUDIO] ?: true,
            resumeVideoPosition = prefs[Keys.RESUME_VIDEO_POSITION] ?: true,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_PLAYBACK_SPEED] ?: 1.0f,
            sortOption = runCatching { SortOption.valueOf(sortOptionName) }
                .getOrDefault(SortOption.DATE_ADDED),
            sortDirection = runCatching { SortDirection.valueOf(sortDirectionName) }
                .getOrDefault(SortDirection.DESCENDING),
            videoSortOption = runCatching {
                SortOption.valueOf(prefs[Keys.VIDEO_SORT_OPTION] ?: SortOption.DATE_ADDED.name)
            }.getOrDefault(SortOption.DATE_ADDED),
            videoSortDirection = runCatching {
                SortDirection.valueOf(prefs[Keys.VIDEO_SORT_DIRECTION] ?: SortDirection.DESCENDING.name)
            }.getOrDefault(SortDirection.DESCENDING),
            seekIntervalSec = (prefs[Keys.SEEK_INTERVAL_SEC] ?: 10).coerceIn(5, 60),
            backgroundVideoPlayback = prefs[Keys.BACKGROUND_VIDEO_PLAYBACK] ?: false,
            videoViewMode = runCatching {
                VideoViewMode.valueOf(prefs[Keys.VIDEO_VIEW_MODE] ?: VideoViewMode.GRID.name)
            }.getOrDefault(VideoViewMode.GRID),
            defaultAspectRatio = runCatching { VideoAspectRatio.valueOf(aspectName) }
                .getOrDefault(VideoAspectRatio.FIT),
            subtitleFontSizeSp = (prefs[Keys.SUBTITLE_FONT_SIZE_SP] ?: 18f).coerceIn(12f, 32f),
            subtitleEdgeStyle = runCatching { SubtitleEdgeStyle.valueOf(edgeStyleName) }
                .getOrDefault(SubtitleEdgeStyle.OUTLINE),
            subtitleBackgroundOpacity = (prefs[Keys.SUBTITLE_BG_OPACITY] ?: 0.45f).coerceIn(0f, 1f),
            subtitleDelayMs = (prefs[Keys.SUBTITLE_DELAY_MS] ?: 0L).coerceIn(-10_000L, 10_000L),
            subtitleTextColor = runCatching { SubtitleColorPreset.valueOf(subColorName) }
                .getOrDefault(SubtitleColorPreset.WHITE),
            subtitleBottomPaddingPercent = (prefs[Keys.SUBTITLE_BOTTOM_PADDING_PCT] ?: 8).coerceIn(2, 30),
            controlsAutoHideSec = (prefs[Keys.CONTROLS_AUTO_HIDE_SEC] ?: 4).coerceIn(2, 10),
            gestureConfig = VideoGestureConfig(
                doubleTapSeekEnabled = prefs[Keys.GESTURE_DOUBLE_TAP_SEEK] ?: true,
                doubleTapPlayPauseEnabled = prefs[Keys.GESTURE_DOUBLE_TAP_PLAY] ?: true,
                horizontalSwipeSeekEnabled = prefs[Keys.GESTURE_HORIZ_SEEK] ?: true,
                verticalSwipeBrightnessEnabled = prefs[Keys.GESTURE_VERT_BRIGHTNESS] ?: true,
                verticalSwipeVolumeEnabled = prefs[Keys.GESTURE_VERT_VOLUME] ?: true,
                pinchZoomEnabled = prefs[Keys.GESTURE_PINCH_ZOOM] ?: true,
                longPressSpeedBoostEnabled = prefs[Keys.GESTURE_LONG_PRESS_BOOST] ?: true,
                longPressBoostSpeed = (prefs[Keys.GESTURE_LONG_PRESS_SPEED] ?: 2.0f).coerceIn(1.5f, 3.0f)
            ),
            crossfadeDurationSec = (prefs[Keys.CROSSFADE_DURATION_SEC] ?: 0).coerceIn(0, 12),
            gaplessPlaybackEnabled = prefs[Keys.GAPLESS_PLAYBACK_ENABLED] ?: true,
            loudnessNormalizationEnabled = prefs[Keys.LOUDNESS_NORMALIZATION_ENABLED] ?: false,
            loudnessTargetGainMb = (prefs[Keys.LOUDNESS_TARGET_GAIN_MB] ?: 600).coerceIn(0, 1500),
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID],
            autoPipEnabled = prefs[Keys.AUTO_PIP_ENABLED] ?: true,
            aiCloudConsentGranted = prefs[Keys.AI_CLOUD_CONSENT_GRANTED] ?: false,
            aiPreferredMode = runCatching {
                AiProviderMode.valueOf(prefs[Keys.AI_PREFERRED_MODE] ?: AiProviderMode.AUTO.name)
            }.getOrDefault(AiProviderMode.AUTO),
            activityRecommendationsEnabled = prefs[Keys.ACTIVITY_RECOMMENDATIONS_ENABLED] ?: true,
            preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO_LANG] ?: "",
            preferredSubtitleLanguage = prefs[Keys.PREFERRED_SUBTITLE_LANG] ?: "en",
            autoNextEnabled = prefs[Keys.AUTO_NEXT_ENABLED] ?: true,
            vaultAutoLockMinutes = prefs[Keys.VAULT_AUTO_LOCK_MINUTES] ?: 1,
            themeAccentPreset = runCatching {
                ThemeAccentPreset.valueOf(prefs[Keys.THEME_ACCENT_PRESET] ?: ThemeAccentPreset.ACID_LIME.name)
            }.getOrDefault(ThemeAccentPreset.ACID_LIME),
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB] ?: 0xFFB8FF4A,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            fontScaleMultiplier = (prefs[Keys.FONT_SCALE_MULTIPLIER] ?: 1.0f).coerceIn(0.85f, 1.30f),
            uiDensityMode = runCatching {
                UiDensityMode.valueOf(prefs[Keys.UI_DENSITY_MODE] ?: UiDensityMode.BALANCED.name)
            }.getOrDefault(UiDensityMode.BALANCED),
            themeMode = runCatching {
                AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK.name)
            }.getOrDefault(AppThemeMode.DARK),
            activePersonalizationProfileId = prefs[Keys.ACTIVE_PERSONALIZATION_PROFILE_ID],
            localDiscoveryConsentGranted = prefs[Keys.LOCAL_DISCOVERY_CONSENT] ?: false,
            androidAutoSettings = AndroidAutoSettings(
                enabled = prefs[Keys.AUTO_ENABLED] ?: true,
                browseTreeShowRecent = prefs[Keys.AUTO_SHOW_RECENT] ?: true,
                browseTreeShowFavorites = prefs[Keys.AUTO_SHOW_FAVORITES] ?: true,
                browseTreeShowPlaylists = prefs[Keys.AUTO_SHOW_PLAYLISTS] ?: true,
                showArtworkInCar = prefs[Keys.AUTO_SHOW_ARTWORK] ?: true,
                resumeOnConnect = prefs[Keys.AUTO_RESUME_CONNECT] ?: true,
                voiceSearchEnabled = prefs[Keys.AUTO_VOICE_SEARCH] ?: true
            ),
            continuityDeviceId = prefs[Keys.CONTINUITY_DEVICE_ID] ?: "",
            continuityDeviceName = prefs[Keys.CONTINUITY_DEVICE_NAME] ?: android.os.Build.MODEL.orEmpty().ifBlank { "Playo Android" },
            continuitySyncPositions = prefs[Keys.CONTINUITY_SYNC_POSITIONS] ?: true,
            continuitySyncPlaylists = prefs[Keys.CONTINUITY_SYNC_PLAYLISTS] ?: true,
            continuitySyncBookmarks = prefs[Keys.CONTINUITY_SYNC_BOOKMARKS] ?: true,
            continuitySyncNotes = prefs[Keys.CONTINUITY_SYNC_NOTES] ?: false,
            continuitySyncPreferences = prefs[Keys.CONTINUITY_SYNC_PREFS] ?: true,
            continuityConflictPolicy = runCatching {
                ConflictPolicy.valueOf(prefs[Keys.CONTINUITY_CONFLICT_POLICY] ?: ConflictPolicy.ASK_USER.name)
            }.getOrDefault(ConflictPolicy.ASK_USER),
            continuityWifiOnly = prefs[Keys.CONTINUITY_WIFI_ONLY] ?: true,
            continuityLastSyncedAtMs = prefs[Keys.CONTINUITY_LAST_SYNCED_MS] ?: 0L,
            allowInsecureHttpStreams = prefs[Keys.ALLOW_INSECURE_HTTP] ?: false,
            excludedFolderPaths = prefs[Keys.EXCLUDED_FOLDER_PATHS] ?: emptySet(),
            stopPlaybackOnTaskRemoved = prefs[Keys.STOP_PLAYBACK_ON_TASK_REMOVED] ?: true,
            hideVoiceNotesAndRecordings = prefs[Keys.HIDE_VOICE_NOTES_AND_RECORDINGS] ?: false,
            recentSearchQueries = decodeRecentSearches(prefs[Keys.RECENT_SEARCH_QUERIES])
        )
    }

    val playbackSnapshotFlow: Flow<PersistedPlaybackSnapshot> = context.mediaXDataStore.data.map { prefs ->
        val repeatName = prefs[Keys.LAST_REPEAT_MODE] ?: RepeatMode.OFF.name
        val modeName = prefs[Keys.LAST_PLAYBACK_MODE] ?: LastPlaybackMode.NONE.name
        PersistedPlaybackSnapshot(
            currentMediaId = prefs[Keys.LAST_MEDIA_ID],
            positionMs = (prefs[Keys.LAST_POSITION_MS] ?: 0L).coerceAtLeast(0L),
            shuffleEnabled = prefs[Keys.LAST_SHUFFLE_ENABLED] ?: false,
            repeatMode = runCatching { RepeatMode.valueOf(repeatName) }.getOrDefault(RepeatMode.OFF),
            playbackSpeed = prefs[Keys.LAST_PLAYBACK_SPEED] ?: 1.0f,
            lastMode = runCatching { LastPlaybackMode.valueOf(modeName) }.getOrDefault(LastPlaybackMode.NONE)
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.mediaXDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setAutoScanOnLaunch(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.AUTO_SCAN_ON_LAUNCH] = enabled }
    }

    suspend fun setHideShortAudioClips(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.HIDE_SHORT_AUDIO] = enabled }
    }

    suspend fun setResumeVideoPosition(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.RESUME_VIDEO_POSITION] = enabled }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.mediaXDataStore.edit { it[Keys.DEFAULT_PLAYBACK_SPEED] = speed }
    }

    suspend fun setSort(option: SortOption, direction: SortDirection) {
        context.mediaXDataStore.edit {
            it[Keys.SORT_OPTION] = option.name
            it[Keys.SORT_DIRECTION] = direction.name
        }
    }

    suspend fun setVideoSort(option: SortOption, direction: SortDirection) {
        context.mediaXDataStore.edit {
            it[Keys.VIDEO_SORT_OPTION] = option.name
            it[Keys.VIDEO_SORT_DIRECTION] = direction.name
        }
    }

    suspend fun setSeekIntervalSec(seconds: Int) {
        context.mediaXDataStore.edit { it[Keys.SEEK_INTERVAL_SEC] = seconds.coerceIn(5, 60) }
    }

    suspend fun setBackgroundVideoPlayback(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.BACKGROUND_VIDEO_PLAYBACK] = enabled }
    }

    suspend fun setVideoViewMode(mode: VideoViewMode) {
        context.mediaXDataStore.edit { it[Keys.VIDEO_VIEW_MODE] = mode.name }
    }

    suspend fun setDefaultAspectRatio(aspectRatio: VideoAspectRatio) {
        context.mediaXDataStore.edit { it[Keys.DEFAULT_ASPECT_RATIO] = aspectRatio.name }
    }

    suspend fun setSubtitleStyle(
        fontSizeSp: Float,
        edgeStyle: SubtitleEdgeStyle,
        backgroundOpacity: Float,
        delayMs: Long,
        textColor: SubtitleColorPreset = SubtitleColorPreset.WHITE,
        bottomPaddingPercent: Int = 8
    ) {
        context.mediaXDataStore.edit {
            it[Keys.SUBTITLE_FONT_SIZE_SP] = fontSizeSp.coerceIn(12f, 32f)
            it[Keys.SUBTITLE_EDGE_STYLE] = edgeStyle.name
            it[Keys.SUBTITLE_BG_OPACITY] = backgroundOpacity.coerceIn(0f, 1f)
            it[Keys.SUBTITLE_DELAY_MS] = delayMs.coerceIn(-10_000L, 10_000L)
            it[Keys.SUBTITLE_TEXT_COLOR] = textColor.name
            it[Keys.SUBTITLE_BOTTOM_PADDING_PCT] = bottomPaddingPercent.coerceIn(2, 30)
        }
    }

    suspend fun setControlsAutoHideSec(seconds: Int) {
        context.mediaXDataStore.edit { it[Keys.CONTROLS_AUTO_HIDE_SEC] = seconds.coerceIn(2, 10) }
    }

    suspend fun setGestureConfig(config: VideoGestureConfig) {
        context.mediaXDataStore.edit {
            it[Keys.GESTURE_DOUBLE_TAP_SEEK] = config.doubleTapSeekEnabled
            it[Keys.GESTURE_DOUBLE_TAP_PLAY] = config.doubleTapPlayPauseEnabled
            it[Keys.GESTURE_HORIZ_SEEK] = config.horizontalSwipeSeekEnabled
            it[Keys.GESTURE_VERT_BRIGHTNESS] = config.verticalSwipeBrightnessEnabled
            it[Keys.GESTURE_VERT_VOLUME] = config.verticalSwipeVolumeEnabled
            it[Keys.GESTURE_PINCH_ZOOM] = config.pinchZoomEnabled
            it[Keys.GESTURE_LONG_PRESS_BOOST] = config.longPressSpeedBoostEnabled
            it[Keys.GESTURE_LONG_PRESS_SPEED] = config.longPressBoostSpeed.coerceIn(1.5f, 3.0f)
        }
    }

    suspend fun setCrossfadeDurationSec(seconds: Int) {
        context.mediaXDataStore.edit { it[Keys.CROSSFADE_DURATION_SEC] = seconds.coerceIn(0, 12) }
    }

    suspend fun setGaplessPlaybackEnabled(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.GAPLESS_PLAYBACK_ENABLED] = enabled }
    }

    suspend fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int) {
        context.mediaXDataStore.edit {
            it[Keys.LOUDNESS_NORMALIZATION_ENABLED] = enabled
            it[Keys.LOUDNESS_TARGET_GAIN_MB] = targetGainMb.coerceIn(0, 1500)
        }
    }

    suspend fun setActiveProfileId(profileId: Long?) {
        context.mediaXDataStore.edit {
            if (profileId == null) {
                it.remove(Keys.ACTIVE_PROFILE_ID)
            } else {
                it[Keys.ACTIVE_PROFILE_ID] = profileId
            }
        }
    }

    suspend fun setAutoPipEnabled(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.AUTO_PIP_ENABLED] = enabled }
    }

    suspend fun savePlaybackSnapshot(
        currentMediaId: String?,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        playbackSpeed: Float,
        lastMode: LastPlaybackMode
    ) {
        context.mediaXDataStore.edit {
            if (currentMediaId == null) {
                it.remove(Keys.LAST_MEDIA_ID)
            } else {
                it[Keys.LAST_MEDIA_ID] = currentMediaId
            }
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            it[Keys.LAST_SHUFFLE_ENABLED] = shuffleEnabled
            it[Keys.LAST_REPEAT_MODE] = repeatMode.name
            it[Keys.LAST_PLAYBACK_SPEED] = playbackSpeed
            it[Keys.LAST_PLAYBACK_MODE] = lastMode.name
        }
    }

    suspend fun setAiCloudConsentGranted(granted: Boolean) {
        context.mediaXDataStore.edit { it[Keys.AI_CLOUD_CONSENT_GRANTED] = granted }
    }

    suspend fun setAiPreferredMode(mode: AiProviderMode) {
        context.mediaXDataStore.edit { it[Keys.AI_PREFERRED_MODE] = mode.name }
    }

    suspend fun setActivityRecommendationsEnabled(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.ACTIVITY_RECOMMENDATIONS_ENABLED] = enabled }
    }

    suspend fun setPreferredAudioLanguage(language: String) {
        context.mediaXDataStore.edit { it[Keys.PREFERRED_AUDIO_LANG] = language.trim() }
    }

    suspend fun setPreferredSubtitleLanguage(language: String) {
        context.mediaXDataStore.edit { it[Keys.PREFERRED_SUBTITLE_LANG] = language.trim().ifEmpty { "en" } }
    }

    suspend fun setAutoNextEnabled(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.AUTO_NEXT_ENABLED] = enabled }
    }

    suspend fun setVaultAutoLockMinutes(minutes: Int) {
        context.mediaXDataStore.edit { it[Keys.VAULT_AUTO_LOCK_MINUTES] = minutes }
    }

    suspend fun applyThemePersonalization(config: ThemePersonalizationConfig) {
        context.mediaXDataStore.edit {
            it[Keys.THEME_ACCENT_PRESET] = config.accentPreset.name
            it[Keys.CUSTOM_ACCENT_ARGB] = config.customAccentArgb
            it[Keys.USE_DYNAMIC_COLOR] = config.useDynamicColor
            it[Keys.REDUCED_MOTION] = config.reducedMotion
            it[Keys.FONT_SCALE_MULTIPLIER] = config.fontScaleMultiplier.coerceIn(0.85f, 1.30f)
            it[Keys.UI_DENSITY_MODE] = config.densityMode.name
            it[Keys.THEME_MODE] = config.themeMode.name
        }
    }

    suspend fun setActivePersonalizationProfileId(profileId: Long?) {
        context.mediaXDataStore.edit {
            if (profileId == null) {
                it.remove(Keys.ACTIVE_PERSONALIZATION_PROFILE_ID)
            } else {
                it[Keys.ACTIVE_PERSONALIZATION_PROFILE_ID] = profileId
            }
        }
    }

    suspend fun setLocalDiscoveryConsentGranted(granted: Boolean) {
        context.mediaXDataStore.edit { it[Keys.LOCAL_DISCOVERY_CONSENT] = granted }
    }

    suspend fun updateAndroidAutoSettings(settings: AndroidAutoSettings) {
        context.mediaXDataStore.edit {
            it[Keys.AUTO_ENABLED] = settings.enabled
            it[Keys.AUTO_SHOW_RECENT] = settings.browseTreeShowRecent
            it[Keys.AUTO_SHOW_FAVORITES] = settings.browseTreeShowFavorites
            it[Keys.AUTO_SHOW_PLAYLISTS] = settings.browseTreeShowPlaylists
            it[Keys.AUTO_SHOW_ARTWORK] = settings.showArtworkInCar
            it[Keys.AUTO_RESUME_CONNECT] = settings.resumeOnConnect
            it[Keys.AUTO_VOICE_SEARCH] = settings.voiceSearchEnabled
        }
    }

    suspend fun getOrCreateContinuityDeviceId(): String {
        var resolved = ""
        context.mediaXDataStore.edit { prefs ->
            val current = prefs[Keys.CONTINUITY_DEVICE_ID]
            if (!current.isNullOrBlank()) {
                resolved = current
            } else {
                val created = "mxdev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                prefs[Keys.CONTINUITY_DEVICE_ID] = created
                resolved = created
            }
        }
        return resolved
    }

    suspend fun setContinuityDeviceName(name: String) {
        val clean = name.trim().take(64)
        if (clean.isNotBlank()) {
            context.mediaXDataStore.edit { it[Keys.CONTINUITY_DEVICE_NAME] = clean }
        }
    }

    suspend fun updateContinuitySyncOptions(
        syncPositions: Boolean? = null,
        syncPlaylists: Boolean? = null,
        syncBookmarks: Boolean? = null,
        syncNotes: Boolean? = null,
        syncPreferences: Boolean? = null,
        conflictPolicy: ConflictPolicy? = null,
        wifiOnly: Boolean? = null,
        lastSyncedAtMs: Long? = null
    ) {
        context.mediaXDataStore.edit { prefs ->
            syncPositions?.let { prefs[Keys.CONTINUITY_SYNC_POSITIONS] = it }
            syncPlaylists?.let { prefs[Keys.CONTINUITY_SYNC_PLAYLISTS] = it }
            syncBookmarks?.let { prefs[Keys.CONTINUITY_SYNC_BOOKMARKS] = it }
            syncNotes?.let { prefs[Keys.CONTINUITY_SYNC_NOTES] = it }
            syncPreferences?.let { prefs[Keys.CONTINUITY_SYNC_PREFS] = it }
            conflictPolicy?.let { prefs[Keys.CONTINUITY_CONFLICT_POLICY] = it.name }
            wifiOnly?.let { prefs[Keys.CONTINUITY_WIFI_ONLY] = it }
            lastSyncedAtMs?.let { prefs[Keys.CONTINUITY_LAST_SYNCED_MS] = it }
        }
    }

    suspend fun setAllowInsecureHttpStreams(allowed: Boolean) {
        context.mediaXDataStore.edit { it[Keys.ALLOW_INSECURE_HTTP] = allowed }
    }

    suspend fun addExcludedFolderPath(path: String) {
        val clean = path.trim()
        if (clean.isEmpty()) return
        context.mediaXDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDER_PATHS] ?: emptySet()
            prefs[Keys.EXCLUDED_FOLDER_PATHS] = current + clean
        }
    }

    suspend fun removeExcludedFolderPath(path: String) {
        context.mediaXDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDER_PATHS] ?: emptySet()
            prefs[Keys.EXCLUDED_FOLDER_PATHS] = current - path
        }
    }

    suspend fun clearExcludedFolders() {
        context.mediaXDataStore.edit { prefs ->
            prefs.remove(Keys.EXCLUDED_FOLDER_PATHS)
        }
    }

    suspend fun setStopPlaybackOnTaskRemoved(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.STOP_PLAYBACK_ON_TASK_REMOVED] = enabled }
    }

    suspend fun setHideVoiceNotesAndRecordings(enabled: Boolean) {
        context.mediaXDataStore.edit { it[Keys.HIDE_VOICE_NOTES_AND_RECORDINGS] = enabled }
    }

    suspend fun addRecentSearchQuery(query: String) {
        val clean = query.replace('\n', ' ').trim()
        if (clean.isEmpty()) return
        context.mediaXDataStore.edit { prefs ->
            val current = decodeRecentSearches(prefs[Keys.RECENT_SEARCH_QUERIES])
            val updated = buildList {
                add(clean)
                current.forEach { existing ->
                    if (!existing.equals(clean, ignoreCase = true) && size < MAX_RECENT_SEARCHES) {
                        add(existing)
                    }
                }
            }
            prefs[Keys.RECENT_SEARCH_QUERIES] = updated.joinToString("\n")
        }
    }

    suspend fun clearRecentSearchQueries() {
        context.mediaXDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_SEARCH_QUERIES)
        }
    }

    private fun decodeRecentSearches(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_RECENT_SEARCHES)
            .toList()
    }

    private companion object {
        const val MAX_RECENT_SEARCHES = 8
    }
}
