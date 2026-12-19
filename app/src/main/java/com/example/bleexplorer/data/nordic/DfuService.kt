package com.example.bleexplorer.data.nordic

import android.app.Activity
import com.example.bleexplorer.BuildConfig
import com.example.bleexplorer.app.MainActivity
import no.nordicsemi.android.dfu.DfuBaseService

/**
 * Foreground service that performs Nordic DFU (Device Firmware Update) transfers.
 *
 * The heavy lifting (bootloader detection, Secure/Legacy DFU protocol, packet receipt
 * notifications, retries) is implemented by the official Nordic `DfuBaseService`. This
 * subclass only tells the library which activity to open when the user taps the progress
 * notification and whether verbose logging should be enabled.
 */
class DfuService : DfuBaseService() {

    /**
     * Returns the activity launched from the DFU progress notification.
     *
     * @return the app's single activity, so tapping the notification returns to the app.
     */
    override fun getNotificationTarget(): Class<out Activity> = MainActivity::class.java

    /**
     * Enables detailed DFU library logging in debug builds only.
     *
     * @return `true` for debug builds, `false` for release builds.
     */
    override fun isDebug(): Boolean = BuildConfig.DEBUG
}
