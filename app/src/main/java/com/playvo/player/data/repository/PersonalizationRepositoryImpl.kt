package com.playvo.player.data.repository

import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PersonalizationProfileDao
import com.playvo.player.data.local.entity.PersonalizationProfileEntity
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PersonalizationProfileModel
import com.playvo.player.domain.model.RecommendationItemModel
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UiDensityMode
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.repository.PersonalizationRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.util.TranscriptParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersonalizationRepositoryImpl @Inject constructor(
    private val profileDao: PersonalizationProfileDao,
    private val preferencesRepository: PreferencesRepository,
    private val mediaDao: MediaDao,
    private val learningDao: LearningDao
) : PersonalizationRepository {

    override fun observeProfiles(): Flow<List<PersonalizationProfileModel>> =
        profileDao.observeProfiles().map { list -> list.map { it.toDomain() } }

    override suspend fun ensureBuiltInProfilesSeeded() {
        val existing = profileDao.getAllSnapshot()
        if (existing.isNotEmpty()) return
        val defaults = listOf(
            PersonalizationProfileEntity(
                name = "Everyday",
                accentPresetName = ThemeAccentPreset.ACID_LIME.name,
                densityMode = UiDensityMode.BALANCED.name,
                fontScaleMultiplier = 1.0f,
                reducedMotion = false,
                defaultVideoSpeed = 1.0f,
                defaultAspectRatioName = VideoAspectRatio.FIT.name,
                autoNextEnabled = true,
                seekIntervalSec = 10,
                subtitleLanguage = "en",
                preferredAudioLanguage = "",
                isBuiltIn = true
            ),
            PersonalizationProfileEntity(
                name = "Study",
                accentPresetName = ThemeAccentPreset.ELECTRIC_INDIGO.name,
                densityMode = UiDensityMode.COMPACT.name,
                fontScaleMultiplier = 1.05f,
                reducedMotion = true,
                defaultVideoSpeed = 1.25f,
                defaultAspectRatioName = VideoAspectRatio.FIT.name,
                autoNextEnabled = false,
                seekIntervalSec = 5,
                subtitleLanguage = "en",
                preferredAudioLanguage = "en",
                isBuiltIn = true
            ),
            PersonalizationProfileEntity(
                name = "Travel",
                accentPresetName = ThemeAccentPreset.EMERALD_PULSE.name,
                densityMode = UiDensityMode.BALANCED.name,
                fontScaleMultiplier = 1.05f,
                reducedMotion = false,
                defaultVideoSpeed = 1.0f,
                defaultAspectRatioName = VideoAspectRatio.FILL.name,
                autoNextEnabled = true,
                seekIntervalSec = 15,
                subtitleLanguage = "en",
                preferredAudioLanguage = "",
                isBuiltIn = true
            ),
            PersonalizationProfileEntity(
                name = "Night Mode",
                accentPresetName = ThemeAccentPreset.CRIMSON_ROSE.name,
                densityMode = UiDensityMode.BALANCED.name,
                fontScaleMultiplier = 1.0f,
                reducedMotion = true,
                defaultVideoSpeed = 1.0f,
                defaultAspectRatioName = VideoAspectRatio.FIT.name,
                autoNextEnabled = true,
                seekIntervalSec = 10,
                subtitleLanguage = "en",
                preferredAudioLanguage = "",
                isBuiltIn = true
            ),
            PersonalizationProfileEntity(
                name = "Workout",
                accentPresetName = ThemeAccentPreset.AMBER_GOLD.name,
                densityMode = UiDensityMode.COMPACT.name,
                fontScaleMultiplier = 1.10f,
                reducedMotion = false,
                defaultVideoSpeed = 1.05f,
                defaultAspectRatioName = VideoAspectRatio.CROP.name,
                autoNextEnabled = true,
                seekIntervalSec = 30,
                subtitleLanguage = "en",
                preferredAudioLanguage = "",
                isBuiltIn = true
            )
        )
        profileDao.insertAll(defaults)
    }

    override suspend fun activateProfile(profileId: Long) {
        val entity = profileDao.getById(profileId) ?: return
        val profile = entity.toDomain()
        preferencesRepository.applyThemePersonalization(
            ThemePersonalizationConfig(
                accentPreset = profile.accentPreset,
                customAccentArgb = profile.customAccentArgb,
                useDynamicColor = profile.useDynamicColor,
                reducedMotion = profile.reducedMotion,
                fontScaleMultiplier = profile.fontScaleMultiplier,
                densityMode = profile.densityMode
            )
        )
        preferencesRepository.setDefaultPlaybackSpeed(profile.defaultVideoSpeed)
        preferencesRepository.setDefaultAspectRatio(profile.defaultAspectRatio)
        preferencesRepository.setAutoNextEnabled(profile.autoNextEnabled)
        preferencesRepository.setSeekIntervalSec(profile.seekIntervalSec)
        preferencesRepository.setPreferredSubtitleLanguage(profile.subtitleLanguage)
        preferencesRepository.setPreferredAudioLanguage(profile.preferredAudioLanguage)
        preferencesRepository.setActivePersonalizationProfileId(profile.id)
    }

    override suspend fun saveCustomProfile(profile: PersonalizationProfileModel): Long =
        profileDao.upsertProfile(PersonalizationProfileEntity.fromDomain(profile.copy(isBuiltIn = false)))

    override suspend fun deleteCustomProfile(profileId: Long) {
        profileDao.deleteCustomProfile(profileId)
    }

    override fun observeRecommendations(limit: Int): Flow<List<RecommendationItemModel>> =
        combine(
            mediaDao.observeAllMedia(),
            learningDao.observeTranscriptMediaIds(),
            preferencesRepository.preferences
        ) { entities, transcriptIds, prefs ->
            if (!prefs.activityRecommendationsEnabled) {
                return@combine emptyList()
            }
            val items = entities.map { it.toDomain() }
            if (items.isEmpty()) return@combine emptyList()

            val favoriteArtists = items.filter { it.isFavorite || it.playCount >= 2 }
                .map { it.artist }
                .filter { it.isNotBlank() && !it.equals("Unknown Artist", true) }
                .toSet()

            items.mapNotNull { item ->
                var score = 0f
                val reasons = mutableListOf<String>()

                if (item.lastPositionMs > 5_000L && (item.durationMs == 0L || item.lastPositionMs < (item.durationMs * 0.90).toLong())) {
                    score += 5.0f
                    reasons.add("Unfinished — resume at ${TranscriptParser.formatTimestamp(item.lastPositionMs)}")
                }
                if (item.id in transcriptIds) {
                    score += 3.5f
                    reasons.add("Has attached transcript for Watch & Learn")
                }
                if (item.isFavorite) {
                    score += 3.0f
                    reasons.add("Marked as Favorite")
                }
                if (item.artist in favoriteArtists && item.playCount == 0) {
                    score += 2.8f
                    reasons.add("Same artist (${item.artist}) as your frequently played tracks")
                }
                if (item.playCount > 0) {
                    score += minOf(4.0f, item.playCount * 0.8f)
                    reasons.add("Played ${item.playCount} time(s)")
                }
                if (item.playCount == 0 && item.type == MediaType.VIDEO && item.durationMs > 0L) {
                    score += 1.2f
                    reasons.add("Unwatched item in ${item.folderName}")
                }
                if (reasons.isEmpty()) {
                    score = 0.5f
                    reasons.add("Indexed in ${item.folderName}")
                }

                RecommendationItemModel(
                    mediaItem = item,
                    explanation = reasons.first(),
                    score = score
                )
            }
                .sortedByDescending { it.score }
                .take(limit)
        }
}
