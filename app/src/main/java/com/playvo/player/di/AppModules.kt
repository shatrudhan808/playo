package com.playvo.player.di

import android.content.Context
import androidx.room.Room
import com.playvo.player.ai.AiMediaContextProvider
import com.playvo.player.connectivity.CastRepositoryImpl
import com.playvo.player.connectivity.DlnaRepositoryImpl
import com.playvo.player.connectivity.NetworkStreamRepositoryImpl
import com.playvo.player.connectivity.SmbRepositoryImpl
import com.playvo.player.continuity.ContinuityRepositoryImpl
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.dao.AiDao
import com.playvo.player.data.local.dao.ConnectivityDao
import com.playvo.player.data.local.dao.ContinuityDao
import com.playvo.player.data.local.dao.EqualizerPresetDao
import com.playvo.player.data.local.dao.HistoryDao
import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.LyricsDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.MediaPlaybackSettingsDao
import com.playvo.player.data.local.dao.MusicStatisticsDao
import com.playvo.player.data.local.dao.PersonalizationProfileDao
import com.playvo.player.data.local.dao.PlaybackBookmarkDao
import com.playvo.player.data.local.dao.PlaybackProfileDao
import com.playvo.player.data.local.dao.PlaybackQueueDao
import com.playvo.player.data.local.dao.PlaylistDao
import com.playvo.player.data.local.dao.VaultDao
import com.playvo.player.data.repository.AiChatRepositoryImpl
import com.playvo.player.data.repository.AiMediaContextProviderImpl
import com.playvo.player.data.repository.AiSummaryRepositoryImpl
import com.playvo.player.data.repository.BookmarkRepositoryImpl
import com.playvo.player.data.repository.EqualizerRepositoryImpl
import com.playvo.player.data.repository.LearningRepositoryImpl
import com.playvo.player.data.repository.LyricsRepositoryImpl
import com.playvo.player.data.repository.MediaLibraryRepositoryImpl
import com.playvo.player.data.repository.MediaPlaybackSettingsRepositoryImpl
import com.playvo.player.data.repository.MusicStatsRepositoryImpl
import com.playvo.player.data.repository.PersonalizationRepositoryImpl
import com.playvo.player.data.repository.PlaybackHistoryRepositoryImpl
import com.playvo.player.data.repository.PlaybackProfileRepositoryImpl
import com.playvo.player.data.repository.PlaybackRepositoryImpl
import com.playvo.player.data.repository.PlaylistRepositoryImpl
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.data.repository.SmartDiscoveryRepositoryImpl
import com.playvo.player.data.repository.TranscriptRepositoryImpl
import com.playvo.player.data.repository.VaultRepositoryImpl
import com.playvo.player.domain.repository.AiChatRepository
import com.playvo.player.domain.repository.AiSummaryRepository
import com.playvo.player.domain.repository.BookmarkRepository
import com.playvo.player.domain.repository.CastRepository
import com.playvo.player.domain.repository.ContinuityRepository
import com.playvo.player.domain.repository.DlnaRepository
import com.playvo.player.domain.repository.EqualizerRepository
import com.playvo.player.domain.repository.LearningRepository
import com.playvo.player.domain.repository.LyricsRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.MediaPlaybackSettingsRepository
import com.playvo.player.domain.repository.MusicStatsRepository
import com.playvo.player.domain.repository.NetworkStreamRepository
import com.playvo.player.domain.repository.PersonalizationRepository
import com.playvo.player.domain.repository.PlaybackHistoryRepository
import com.playvo.player.domain.repository.PlaybackProfileRepository
import com.playvo.player.domain.repository.PlaybackRepository
import com.playvo.player.domain.repository.PlaylistRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.SmartDiscoveryRepository
import com.playvo.player.domain.repository.SmbRepository
import com.playvo.player.domain.repository.TranscriptRepository
import com.playvo.player.domain.repository.VaultRepository
import com.playvo.player.player.Media3PlayerController
import com.playvo.player.player.PlayerController
import com.playvo.player.vault.AndroidKeyStoreMasterKeyProvider
import com.playvo.player.vault.MasterKeyProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideMediaXDatabase(
        @ApplicationContext context: Context
    ): MediaXDatabase = Room.databaseBuilder(
        context,
        MediaXDatabase::class.java,
        "mediax_database"
    ).addMigrations(
        MediaXDatabase.MIGRATION_1_2,
        MediaXDatabase.MIGRATION_2_3,
        MediaXDatabase.MIGRATION_3_4,
        MediaXDatabase.MIGRATION_4_5,
        MediaXDatabase.MIGRATION_5_6,
        MediaXDatabase.MIGRATION_6_7
    ).build()

    @Provides
    fun provideMediaDao(db: MediaXDatabase): MediaDao = db.mediaDao()

    @Provides
    fun providePlaylistDao(db: MediaXDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideHistoryDao(db: MediaXDatabase): HistoryDao = db.historyDao()

    @Provides
    fun providePlaybackQueueDao(db: MediaXDatabase): PlaybackQueueDao = db.playbackQueueDao()

    @Provides
    fun provideEqualizerPresetDao(db: MediaXDatabase): EqualizerPresetDao = db.equalizerPresetDao()

    @Provides
    fun providePlaybackBookmarkDao(db: MediaXDatabase): PlaybackBookmarkDao = db.playbackBookmarkDao()

    @Provides
    fun providePlaybackProfileDao(db: MediaXDatabase): PlaybackProfileDao = db.playbackProfileDao()

    @Provides
    fun provideLyricsDao(db: MediaXDatabase): LyricsDao = db.lyricsDao()

    @Provides
    fun provideMusicStatisticsDao(db: MediaXDatabase): MusicStatisticsDao = db.musicStatisticsDao()

    @Provides
    fun provideMediaPlaybackSettingsDao(db: MediaXDatabase): MediaPlaybackSettingsDao =
        db.mediaPlaybackSettingsDao()

    @Provides
    fun provideAiDao(db: MediaXDatabase): AiDao = db.aiDao()

    @Provides
    fun provideLearningDao(db: MediaXDatabase): LearningDao = db.learningDao()

    @Provides
    fun provideVaultDao(db: MediaXDatabase): VaultDao = db.vaultDao()

    @Provides
    fun providePersonalizationProfileDao(db: MediaXDatabase): PersonalizationProfileDao =
        db.personalizationProfileDao()

    @Provides
    fun provideConnectivityDao(db: MediaXDatabase): ConnectivityDao = db.connectivityDao()

    @Provides
    fun provideContinuityDao(db: MediaXDatabase): ContinuityDao = db.continuityDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMediaLibraryRepository(
        impl: MediaLibraryRepositoryImpl
    ): MediaLibraryRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistRepository(
        impl: PlaylistRepositoryImpl
    ): PlaylistRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackHistoryRepository(
        impl: PlaybackHistoryRepositoryImpl
    ): PlaybackHistoryRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(
        impl: PreferencesRepositoryImpl
    ): PreferencesRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackRepository(
        impl: PlaybackRepositoryImpl
    ): PlaybackRepository

    @Binds
    @Singleton
    abstract fun bindBookmarkRepository(
        impl: BookmarkRepositoryImpl
    ): BookmarkRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackProfileRepository(
        impl: PlaybackProfileRepositoryImpl
    ): PlaybackProfileRepository

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(
        impl: LyricsRepositoryImpl
    ): LyricsRepository

    @Binds
    @Singleton
    abstract fun bindEqualizerRepository(
        impl: EqualizerRepositoryImpl
    ): EqualizerRepository

    @Binds
    @Singleton
    abstract fun bindMusicStatsRepository(
        impl: MusicStatsRepositoryImpl
    ): MusicStatsRepository

    @Binds
    @Singleton
    abstract fun bindMediaPlaybackSettingsRepository(
        impl: MediaPlaybackSettingsRepositoryImpl
    ): MediaPlaybackSettingsRepository

    @Binds
    @Singleton
    abstract fun bindPlayerController(
        impl: Media3PlayerController
    ): PlayerController

    // Phase 4 bindings
    @Binds
    @Singleton
    abstract fun bindMasterKeyProvider(
        impl: AndroidKeyStoreMasterKeyProvider
    ): MasterKeyProvider

    @Binds
    @Singleton
    abstract fun bindVaultRepository(
        impl: VaultRepositoryImpl
    ): VaultRepository

    @Binds
    @Singleton
    abstract fun bindTranscriptRepository(
        impl: TranscriptRepositoryImpl
    ): TranscriptRepository

    @Binds
    @Singleton
    abstract fun bindLearningRepository(
        impl: LearningRepositoryImpl
    ): LearningRepository

    @Binds
    @Singleton
    abstract fun bindAiMediaContextProvider(
        impl: AiMediaContextProviderImpl
    ): AiMediaContextProvider

    @Binds
    @Singleton
    abstract fun bindAiChatRepository(
        impl: AiChatRepositoryImpl
    ): AiChatRepository

    @Binds
    @Singleton
    abstract fun bindAiSummaryRepository(
        impl: AiSummaryRepositoryImpl
    ): AiSummaryRepository

    @Binds
    @Singleton
    abstract fun bindSmartDiscoveryRepository(
        impl: SmartDiscoveryRepositoryImpl
    ): SmartDiscoveryRepository

    @Binds
    @Singleton
    abstract fun bindPersonalizationRepository(
        impl: PersonalizationRepositoryImpl
    ): PersonalizationRepository

    // Phase 5 bindings
    @Binds
    @Singleton
    abstract fun bindCastRepository(
        impl: CastRepositoryImpl
    ): CastRepository

    @Binds
    @Singleton
    abstract fun bindDlnaRepository(
        impl: DlnaRepositoryImpl
    ): DlnaRepository

    @Binds
    @Singleton
    abstract fun bindSmbRepository(
        impl: SmbRepositoryImpl
    ): SmbRepository

    @Binds
    @Singleton
    abstract fun bindNetworkStreamRepository(
        impl: NetworkStreamRepositoryImpl
    ): NetworkStreamRepository

    @Binds
    @Singleton
    abstract fun bindContinuityRepository(
        impl: ContinuityRepositoryImpl
    ): ContinuityRepository
}
