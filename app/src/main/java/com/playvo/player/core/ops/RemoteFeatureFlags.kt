package com.playvo.player.core.ops

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runtime feature flags & kill-switches with safe offline defaults.
 * Ready to be driven by Firebase Remote Config fetch/activate without changing call sites.
 */
data class FeatureFlagValues(
    val aiCloudEnabled: Boolean = true,
    val aiDailyQuota: Int = 30,
    val continuitySyncEnabled: Boolean = true,
    val networkStreamingEnabled: Boolean = true,
    val castEnabled: Boolean = true,
    val lowRamVisualEffectsDisabled: Boolean = false,
    val adsEnabled: Boolean = false,
    val maxSyncPageSize: Int = 200
)

@Singleton
class RemoteFeatureFlags @Inject constructor() {

    private val _flags = MutableStateFlow(FeatureFlagValues())
    val flags: StateFlow<FeatureFlagValues> = _flags.asStateFlow()

    val current: FeatureFlagValues
        get() = _flags.value

    fun applyRemoteValues(values: Map<String, String>) {
        val prev = _flags.value
        _flags.value = prev.copy(
            aiCloudEnabled = values["ai_cloud_enabled"]?.toBooleanStrictOrNull() ?: prev.aiCloudEnabled,
            aiDailyQuota = values["ai_daily_quota"]?.toIntOrNull()?.coerceIn(1, 500) ?: prev.aiDailyQuota,
            continuitySyncEnabled = values["continuity_sync_enabled"]?.toBooleanStrictOrNull() ?: prev.continuitySyncEnabled,
            networkStreamingEnabled = values["network_streaming_enabled"]?.toBooleanStrictOrNull() ?: prev.networkStreamingEnabled,
            castEnabled = values["cast_enabled"]?.toBooleanStrictOrNull() ?: prev.castEnabled,
            lowRamVisualEffectsDisabled = values["low_ram_fx_disabled"]?.toBooleanStrictOrNull() ?: prev.lowRamVisualEffectsDisabled,
            adsEnabled = values["ads_enabled"]?.toBooleanStrictOrNull() ?: prev.adsEnabled,
            maxSyncPageSize = values["max_sync_page_size"]?.toIntOrNull()?.coerceIn(25, 500) ?: prev.maxSyncPageSize
        )
    }

    fun update(transform: (FeatureFlagValues) -> FeatureFlagValues) {
        _flags.value = transform(_flags.value)
    }
}
