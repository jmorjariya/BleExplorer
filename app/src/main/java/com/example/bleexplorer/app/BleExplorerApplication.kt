package com.example.bleexplorer.app

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.bleexplorer.data.repository.BleRepositoryImpl
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point.
 *
 * Annotated with [HiltAndroidApp] so Hilt generates the application-level component that
 * owns every `@Singleton` BLE object (scanner, connection manager, repository). Keeping
 * those objects at application scope is what lets BLE connections survive configuration
 * changes such as rotation or folding/unfolding a foldable device.
 */
@HiltAndroidApp
class BleExplorerApplication : Application() {

    @Inject
    lateinit var repository: BleRepositoryImpl

    /**
     * Registers the repository with the process lifecycle so scanning stops when the whole
     * app moves to the background (ProcessLifecycleOwner ignores configuration changes).
     */
    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(repository)
    }
}
