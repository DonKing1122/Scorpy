package com.scorpy.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.scorpy.app.data.call.AndroidCallAudioEngine
import com.scorpy.app.data.call.AndroidCallNotifier
import com.scorpy.app.data.call.CallAudioEngine
import com.scorpy.app.data.call.CallNotifier
import com.scorpy.app.data.chat.ChatDao
import com.scorpy.app.data.chat.ChatSessionManager
import com.scorpy.app.data.chat.RoomChatHistoryRepository
import com.scorpy.app.data.chat.ScorpyDatabase
import com.scorpy.app.data.locale.AppCompatLocaleManager
import com.scorpy.app.data.nearby.GmsNearbyTransport
import com.scorpy.app.data.nearby.NearbyRepositoryImpl
import com.scorpy.app.data.nearby.NearbyTransport
import com.scorpy.app.data.settings.SettingsRepositoryImpl
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatPeerDirectory
import com.scorpy.app.domain.locale.AppLocaleManager
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.repository.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("scorpy_settings") },
    )

    @Provides
    @Singleton
    fun provideSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository = impl

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ScorpyDatabase =
        Room.databaseBuilder(context, ScorpyDatabase::class.java, "scorpy.db").build()

    @Provides
    @Singleton
    fun provideChatDao(database: ScorpyDatabase): ChatDao = database.chatDao()

    @Provides
    @Singleton
    fun provideChatHistoryRepository(impl: RoomChatHistoryRepository): ChatHistoryRepository = impl

    @Provides
    @Singleton
    fun provideChatPeerDirectory(impl: ChatSessionManager): ChatPeerDirectory = impl

    @Provides
    @Singleton
    fun provideCallAudioEngine(impl: AndroidCallAudioEngine): CallAudioEngine = impl

    @Provides
    @Singleton
    fun provideCallNotifier(impl: AndroidCallNotifier): CallNotifier = impl

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideLocaleManager(impl: AppCompatLocaleManager): AppLocaleManager = impl

    @Provides
    @Singleton
    fun provideNearbyTransport(impl: GmsNearbyTransport): NearbyTransport = impl

    @Provides
    @Singleton
    fun provideNearbyRepository(impl: NearbyRepositoryImpl): NearbyRepository = impl
}

