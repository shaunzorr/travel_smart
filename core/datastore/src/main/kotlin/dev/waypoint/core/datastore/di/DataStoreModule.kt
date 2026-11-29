package dev.waypoint.core.datastore.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.datastore.ApiKeyStore
import dev.waypoint.core.datastore.SecretsStore
import dev.waypoint.core.datastore.TinkApiKeyStore
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataStoreModule {

    @Binds abstract fun apiKeyStore(impl: TinkApiKeyStore): ApiKeyStore

    companion object {
        @Provides @Singleton
        fun settings(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

        @Provides @Singleton
        fun cloudBackup(@ApplicationContext context: Context): dev.waypoint.core.datastore.CloudBackupPrefs =
            dev.waypoint.core.datastore.CloudBackupPrefs(context)

        @Provides @Singleton @SecretsStore
        fun secrets(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("secrets") }
    }
}
