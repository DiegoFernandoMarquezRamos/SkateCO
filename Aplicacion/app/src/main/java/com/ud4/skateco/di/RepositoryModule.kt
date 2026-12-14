package com.ud4.skateco.di

import android.content.Context
import androidx.work.WorkManager
import com.ud4.skateco.data.remote.DefaultSpotRemoteDataSource
import com.ud4.skateco.data.remote.SpotRemoteDataSource
import com.ud4.skateco.data.repository.SpotRepositoryImpl
import com.ud4.skateco.domain.repository.SpotRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSpotRepository(impl: SpotRepositoryImpl): SpotRepository

    @Binds
    @Singleton
    abstract fun bindSpotRemoteDataSource(impl: DefaultSpotRemoteDataSource): SpotRemoteDataSource

    companion object {
        @Provides
        @Singleton
        fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
            WorkManager.getInstance(context)
    }
}
