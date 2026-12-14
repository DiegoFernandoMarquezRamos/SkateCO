package com.ud4.skateco.di

import com.ud4.skateco.data.remote.AndroidNetworkMonitor
import com.ud4.skateco.data.remote.AuthInterceptor
import com.ud4.skateco.data.remote.NetworkMonitor
import com.ud4.skateco.data.remote.OkHttpS3DirectUploader
import com.ud4.skateco.data.remote.S3DirectUploader
import com.ud4.skateco.data.remote.SkateCOApiService
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {

    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(impl: AndroidNetworkMonitor): NetworkMonitor

    @Binds
    @Singleton
    abstract fun bindS3DirectUploader(impl: OkHttpS3DirectUploader): S3DirectUploader

    companion object {
        private const val LOCAL_BASE_URL = "http://localhost:8081/"

        @Provides
        @Singleton
        fun provideJson(): Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        @Provides
        @Singleton
        fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient =
            OkHttpClient.Builder()
                .addInterceptor(authInterceptor)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

        @Provides
        @Singleton
        fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit =
            Retrofit.Builder()
                .baseUrl(LOCAL_BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()

        @Provides
        @Singleton
        fun provideSkateCOApiService(retrofit: Retrofit): SkateCOApiService =
            retrofit.create(SkateCOApiService::class.java)
    }
}
