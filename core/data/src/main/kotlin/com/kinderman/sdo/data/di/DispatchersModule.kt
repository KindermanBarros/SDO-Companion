package com.kinderman.sdo.data.di

import com.kinderman.sdo.domain.model.AppDispatchers
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IsDevEnvironment

@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {
    @Provides
    @Singleton
    fun provideAppDispatchers(): AppDispatchers = AppDispatchers(
        io = Dispatchers.IO,
        default = Dispatchers.Default,
    )

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(dispatchers: AppDispatchers): CoroutineDispatcher = dispatchers.io

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(dispatchers: AppDispatchers): CoroutineDispatcher = dispatchers.default
}
