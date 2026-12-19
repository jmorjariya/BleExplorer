package com.example.bleexplorer.di

import com.example.bleexplorer.core.common.ApplicationScope
import com.example.bleexplorer.core.common.DefaultDispatcher
import com.example.bleexplorer.core.common.IoDispatcher
import com.example.bleexplorer.core.utils.SystemTimeProvider
import com.example.bleexplorer.core.utils.TimeProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** App-wide infrastructure bindings: dispatchers, the application scope and the clock. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    /** Binds the system clock as [TimeProvider]. */
    @Binds
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider

    companion object {
        /** Provides [Dispatchers.IO] for Binder-bound BLE calls. */
        @Provides
        @IoDispatcher
        fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        /** Provides [Dispatchers.Default] for parsing and list processing. */
        @Provides
        @DefaultDispatcher
        fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

        /**
         * Provides the process-lifetime scope. [SupervisorJob] ensures one failing BLE job
         * cannot cancel unrelated connections or scans.
         */
        @Provides
        @Singleton
        @ApplicationScope
        fun provideApplicationScope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope =
            CoroutineScope(SupervisorJob() + dispatcher)
    }
}
