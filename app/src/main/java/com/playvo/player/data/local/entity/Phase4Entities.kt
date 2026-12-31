package com.playvo.player.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.playvo.player.domain.model.AiConversationModel
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiMessageRole
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.LearningNoteModel
import com.playvo.player.domain.model.LearningSessionModel
import com.playvo.player.domain.model.PersonalizationProfileModel
import com.playvo.player.domain.model.QuizModel
import com.playvo.player.domain.model.QuizQuestionModel
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.UiDensityMode
import com.playvo.player.domain.model.VaultItemModel
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.domain.model.VideoAspectRatio
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(
    tableName = "ai_conversations",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkedMediaId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("linkedMediaId"), Index("updatedAtMs")]
)
data class AiConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val linkedMediaId: String? = null,
    val providerMode: String = AiProviderMode.AUTO.name,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(linkedTitle: String? = null): AiConversationModel = AiConversationModel(
        id = id,
        title = title,
        linkedMediaId = linkedMediaId,
        linkedMediaTitle = linkedTitle,
        providerMode = runCatching { AiProviderMode.valueOf(providerMode) }.getOrDefault(AiProviderMode.AUTO),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )
}

@Entity(
    tableName = "ai_messages",
    foreignKeys = [
        ForeignKey(
            entity = AiConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId"), Index("timestampMs")]
)
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val conversationId: Long,
    val role: String,
    val content: String,
    val contextSourceLabel: String,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): AiMessageModel = AiMessageModel(
        id = id,
        conversationId = conversationId,
        role = runCatching { AiMessageRole.valueOf(role) }.getOrDefault(AiMessageRole.ASSISTANT),
        content = content,
        contextSourceLabel = contextSourceLabel,
        isError = isError,
        timestampMs = timestampMs
    )
}

@Entity(
    tableName = "transcripts",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId")]
)
data class TranscriptEntity(
    @PrimaryKey val mediaId: String,
    val rawText: String,
    val sourceLabel: String = "Local",
    val language: String = "en",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "learning_sessions",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["mediaId"], unique = true), Index("dateDayEpoch"), Index("updatedAtMs")]
)
data class LearningSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val watchedMs: Long = 0L,
    val completed: Boolean = false,
    val lastTimestampMs: Long = 0L,
    val dateDayEpoch: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(mediaTitle: String = "", durationMs: Long = 0L): LearningSessionModel = LearningSessionModel(
        id = id,
        mediaId = mediaId,
        mediaTitle = mediaTitle,
        durationMs = durationMs,
        watchedMs = watchedMs,
        completed = completed,
        lastTimestampMs = lastTimestampMs,
        dateDayEpoch = dateDayEpoch,
        updatedAtMs = updatedAtMs
    )
}

@Entity(
    tableName = "learning_notes",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId"), Index("timestampMs")]
)
data class LearningNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val timestampMs: Long,
    val title: String,
    val content: String,
    val tagsCsv: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(mediaTitle: String = ""): LearningNoteModel = LearningNoteModel(
        id = id,
        mediaId = mediaId,
        mediaTitle = mediaTitle,
        timestampMs = timestampMs,
        title = title,
        content = content,
        tags = tagsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )
}

@Entity(
    tableName = "flashcards",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId")]
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val front: String,
    val back: String,
    val sourceTimestampMs: Long? = null,
    val isAiGenerated: Boolean = false,
    val mastered: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): FlashcardModel = FlashcardModel(
        id = id,
        mediaId = mediaId,
        front = front,
        back = back,
        sourceTimestampMs = sourceTimestampMs,
        isAiGenerated = isAiGenerated,
        mastered = mastered,
        createdAtMs = createdAtMs
    )
}

@Entity(
    tableName = "quizzes",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId")]
)
data class QuizEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val title: String,
    val isAiGenerated: Boolean = false,
    val lastScore: Int = 0,
    val totalQuestions: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(questions: List<QuizQuestionModel> = emptyList()): QuizModel = QuizModel(
        id = id,
        mediaId = mediaId,
        title = title,
        isAiGenerated = isAiGenerated,
        lastScore = lastScore,
        totalQuestions = totalQuestions,
        questions = questions,
        createdAtMs = createdAtMs
    )
}

@Entity(
    tableName = "quiz_questions",
    foreignKeys = [
        ForeignKey(
            entity = QuizEntity::class,
            parentColumns = ["id"],
            childColumns = ["quizId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("quizId")]
)
data class QuizQuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val quizId: Long,
    val question: String,
    val optionsJson: String,
    val correctIndex: Int,
    val explanation: String,
    val timestampMs: Long? = null
) {
    fun toDomain(): QuizQuestionModel = QuizQuestionModel(
        id = id,
        quizId = quizId,
        question = question,
        options = runCatching { Json.decodeFromString<List<String>>(optionsJson) }.getOrDefault(emptyList()),
        correctIndex = correctIndex,
        explanation = explanation,
        timestampMs = timestampMs
    )

    companion object {
        fun fromDomain(quizId: Long, model: QuizQuestionModel): QuizQuestionEntity = QuizQuestionEntity(
            id = model.id,
            quizId = quizId,
            question = model.question,
            optionsJson = Json.encodeToString(model.options),
            correctIndex = model.correctIndex,
            explanation = model.explanation,
            timestampMs = model.timestampMs
        )
    }
}

@Entity(
    tableName = "vault_items",
    indices = [Index("mediaType"), Index("importedAtMs")]
)
data class VaultItemEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val originalMimeType: String,
    val mediaType: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val encryptedFilePath: String,
    val sha256Hex: String,
    val importedAtMs: Long = System.currentTimeMillis(),
    val lastAccessedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): VaultItemModel = VaultItemModel(
        id = id,
        displayName = displayName,
        originalMimeType = originalMimeType,
        mediaType = runCatching { VaultMediaType.valueOf(mediaType) }.getOrDefault(VaultMediaType.VIDEO),
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        encryptedFilePath = encryptedFilePath,
        sha256Hex = sha256Hex,
        importedAtMs = importedAtMs,
        lastAccessedAtMs = lastAccessedAtMs
    )
}

@Entity(tableName = "personalization_profiles")
data class PersonalizationProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val accentPresetName: String = ThemeAccentPreset.ACID_LIME.name,
    val customAccentArgb: Long = 0xFFB8FF4A,
    val useDynamicColor: Boolean = false,
    val densityMode: String = UiDensityMode.BALANCED.name,
    val fontScaleMultiplier: Float = 1.0f,
    val reducedMotion: Boolean = false,
    val defaultVideoSpeed: Float = 1.0f,
    val defaultAspectRatioName: String = VideoAspectRatio.FIT.name,
    val autoNextEnabled: Boolean = true,
    val seekIntervalSec: Int = 10,
    val subtitleLanguage: String = "en",
    val preferredAudioLanguage: String = "",
    val isBuiltIn: Boolean = false
) {
    fun toDomain(): PersonalizationProfileModel = PersonalizationProfileModel(
        id = id,
        name = name,
        accentPreset = runCatching { ThemeAccentPreset.valueOf(accentPresetName) }.getOrDefault(ThemeAccentPreset.ACID_LIME),
        customAccentArgb = customAccentArgb,
        useDynamicColor = useDynamicColor,
        densityMode = runCatching { UiDensityMode.valueOf(densityMode) }.getOrDefault(UiDensityMode.BALANCED),
        fontScaleMultiplier = fontScaleMultiplier,
        reducedMotion = reducedMotion,
        defaultVideoSpeed = defaultVideoSpeed,
        defaultAspectRatio = runCatching { VideoAspectRatio.valueOf(defaultAspectRatioName) }.getOrDefault(VideoAspectRatio.FIT),
        autoNextEnabled = autoNextEnabled,
        seekIntervalSec = seekIntervalSec,
        subtitleLanguage = subtitleLanguage,
        preferredAudioLanguage = preferredAudioLanguage,
        isBuiltIn = isBuiltIn
    )

    companion object {
        fun fromDomain(model: PersonalizationProfileModel): PersonalizationProfileEntity = PersonalizationProfileEntity(
            id = model.id,
            name = model.name,
            accentPresetName = model.accentPreset.name,
            customAccentArgb = model.customAccentArgb,
            useDynamicColor = model.useDynamicColor,
            densityMode = model.densityMode.name,
            fontScaleMultiplier = model.fontScaleMultiplier,
            reducedMotion = model.reducedMotion,
            defaultVideoSpeed = model.defaultVideoSpeed,
            defaultAspectRatioName = model.defaultAspectRatio.name,
            autoNextEnabled = model.autoNextEnabled,
            seekIntervalSec = model.seekIntervalSec,
            subtitleLanguage = model.subtitleLanguage,
            preferredAudioLanguage = model.preferredAudioLanguage,
            isBuiltIn = model.isBuiltIn
        )
    }
}
