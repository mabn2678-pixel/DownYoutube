package com.mohamed.mediaforge.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.work.WorkManager
import com.mohamed.mediaforge.data.local.MediaForgeDatabase
import com.mohamed.mediaforge.data.local.dao.DownloadTaskDao
import com.mohamed.mediaforge.data.remote.OEmbedApi
import com.mohamed.mediaforge.data.repository.DownloadRepositoryImpl
import com.mohamed.mediaforge.domain.repository.DownloadRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

private val Context.mediaForgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mediaforge_theme_preferences"
)

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.mediaForgeDataStore

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MediaForgeDatabase =
        Room.databaseBuilder(
            context,
            MediaForgeDatabase::class.java,
            "mediaforge.db"
        ).fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideDownloadTaskDao(database: MediaForgeDatabase): DownloadTaskDao =
        database.downloadTaskDao()

    @Provides
    fun providePlaylistArchiveDao(database: MediaForgeDatabase): com.mohamed.mediaforge.data.local.dao.PlaylistArchiveDao =
        database.playlistArchiveDao()

    @Provides
    fun provideSavedFolderDao(database: MediaForgeDatabase): com.mohamed.mediaforge.data.local.dao.SavedFolderDao =
        database.savedFolderDao()

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://www.youtube.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideOEmbedApi(retrofit: Retrofit): OEmbedApi =
        retrofit.create(OEmbedApi::class.java)

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindDownloadRepository(impl: DownloadRepositoryImpl): DownloadRepository
}
