package com.example.bleexplorer.di

import android.content.Context
import com.example.bleexplorer.core.bluetooth.AndroidBluetoothStateMonitor
import com.example.bleexplorer.core.bluetooth.BluetoothStateMonitor
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.data.bluetooth.AndroidBleGattClient
import com.example.bleexplorer.data.bluetooth.AndroidBleScanner
import com.example.bleexplorer.data.bluetooth.BleGattClientFactory
import com.example.bleexplorer.data.bluetooth.BleScanner
import com.example.bleexplorer.data.repository.BleRepositoryImpl
import com.example.bleexplorer.domain.repository.BleRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Bluetooth bindings. Every BLE object is a singleton so that connections and scan results
 * outlive Activities and ViewModels. Tests replace this module with fakes.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BleModule {

    /** Binds the Android scanner implementation. */
    @Binds
    @Singleton
    abstract fun bindScanner(impl: AndroidBleScanner): BleScanner

    /** Binds the broadcast-based Bluetooth state monitor. */
    @Binds
    @Singleton
    abstract fun bindStateMonitor(impl: AndroidBluetoothStateMonitor): BluetoothStateMonitor

    /** Binds the repository. */
    @Binds
    @Singleton
    abstract fun bindRepository(impl: BleRepositoryImpl): BleRepository

    companion object {
        /**
         * Provides the factory that creates one [AndroidBleGattClient] per device.
         *
         * @param context application context (never an Activity, to avoid leaks).
         * @param logger diagnostic logger.
         * @return the factory.
         */
        @Provides
        @Singleton
        fun provideGattClientFactory(
            @ApplicationContext context: Context,
            logger: DiagnosticLogger,
        ): BleGattClientFactory =
            BleGattClientFactory { address -> AndroidBleGattClient(context, address, logger) }
    }
}
