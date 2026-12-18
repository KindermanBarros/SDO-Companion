package com.kinderman.sdo.di

import com.kinderman.sdo.BuildConfig
import com.kinderman.sdo.data.di.IsDevEnvironment
import com.kinderman.sdo.domain.model.AppEnvironment
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppBuildConfigModule {
    @Provides
    @IsDevEnvironment
    fun provideIsDevEnvironment(): Boolean = BuildConfig.IS_DEV_ENV

    @Provides
    fun provideAppEnvironment(): AppEnvironment = AppEnvironment(isDev = BuildConfig.IS_DEV_ENV)
}
