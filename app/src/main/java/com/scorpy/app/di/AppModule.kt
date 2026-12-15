package com.scorpy.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.scorpy.app.data.chat.NoOpChatHistoryRepository
import com.scorpy.app.data.locale.AppCompatLocaleManager
import com.scorpy.app.data.nearby.GmsNearbyTransport
import com.scorpy.app.data.nearby.NearbyRepositoryImpl
import com.scorpy.app.data.nearby.NearbyTransport
import com.scorpy.app.data.settings.SettingsRepositoryImpl
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.locale.AppLocaleManager
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.repository.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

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
    fun provideChatHistoryRepository(impl: NoOpChatHistoryRepository): ChatHistoryRepository = impl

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
