package com.example.bleexplorer.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.bleexplorer.core.permissions.BlePermissions
import com.example.bleexplorer.data.model.BondState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Power state of the local Bluetooth adapter. */
enum class BluetoothAvailability(val label: String) {
    UNAVAILABLE("Bluetooth LE not supported"),
    OFF("Bluetooth is off"),
    TURNING_ON("Bluetooth is turning on…"),
    ON("Bluetooth is on"),
    TURNING_OFF("Bluetooth is turning off…"),
}

/**
 * Observes system Bluetooth state: adapter power, bond changes and (on Android ≤ 11)
 * whether location services are on, which those versions require for scan results.
 *
 * Implemented as an interface so ViewModels and the repository can be tested with fakes.
 */
interface BluetoothStateMonitor {
    /** Current adapter state, updated from `ACTION_STATE_CHANGED` broadcasts. */
    val availability: StateFlow<BluetoothAvailability>

    /** Bond-state changes as `(address, state)` pairs from `ACTION_BOND_STATE_CHANGED`. */
    val bondEvents: SharedFlow<Pair<String, BondState>>

    /** `true` on Android versions where scanning requires location services to be on. */
    val locationServicesRequired: Boolean

    /**
     * Checks whether system location services are on.
     *
     * @return `true` when enabled (or when not required on this Android version).
     */
    fun isLocationEnabled(): Boolean

    /**
     * Reads the current bond state of a device.
     *
     * @param address device MAC address.
     * @return the bond state, or [BondState.NONE] when unknown or not permitted.
     */
    fun bondState(address: String): BondState

    /** Re-reads the adapter state, e.g. after returning from the system settings. */
    fun refresh()
}

/**
 * Production [BluetoothStateMonitor] backed by `BroadcastReceiver`s registered on the
 * application context. As a `@Singleton` it lives for the whole process, so the receivers
 * are intentionally never unregistered and cannot leak an Activity.
 */
@Singleton
class AndroidBluetoothStateMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BluetoothStateMonitor {

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    private val _availability = MutableStateFlow(readAvailability())
    override val availability: StateFlow<BluetoothAvailability> = _availability.asStateFlow()

    private val _bondEvents = MutableSharedFlow<Pair<String, BondState>>(extraBufferCapacity = 16)
    override val bondEvents: SharedFlow<Pair<String, BondState>> = _bondEvents.asSharedFlow()

    override val locationServicesRequired: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

    private val receiver = object : BroadcastReceiver() {
        /**
         * Handles adapter-state and bond-state broadcasts. Runs on the main thread but only
         * performs constant-time state updates.
         */
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state =
                        intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    _availability.value = mapAdapterState(state)
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        BluetoothDevice.EXTRA_DEVICE,
                        BluetoothDevice::class.java
                    )
                    val bond = intent.getIntExtra(
                        BluetoothDevice.EXTRA_BOND_STATE,
                        BluetoothDevice.BOND_NONE
                    )
                    if (device != null) _bondEvents.tryEmit(device.address to mapBondState(bond))
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        // System broadcasts: exported is required on Android 14+ for non-protected senders,
        // but these are protected system broadcasts so NOT_EXPORTED is correct and safer.
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    /** Re-reads the adapter state synchronously. */
    override fun refresh() {
        _availability.value = readAvailability()
    }

    /**
     * Checks location services using the API available on this Android version.
     *
     * @return `true` when location is on or not required.
     */
    override fun isLocationEnabled(): Boolean {
        if (!locationServicesRequired) return true
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
        }
    }

    /**
     * Reads bond state, guarding against missing `BLUETOOTH_CONNECT` on Android 12+.
     *
     * @param address device MAC address.
     * @return current bond state.
     */
    @SuppressLint("MissingPermission")
    override fun bondState(address: String): BondState {
        val bt = adapter ?: return BondState.NONE
        if (!BlePermissions.canConnect(context) || !BluetoothAdapter.checkBluetoothAddress(address)) return BondState.NONE
        return runCatching { mapBondState(bt.getRemoteDevice(address).bondState) }.getOrDefault(
            BondState.NONE
        )
    }

    /** Reads the adapter state, mapping a missing adapter to [BluetoothAvailability.UNAVAILABLE]. */
    private fun readAvailability(): BluetoothAvailability =
        if (adapter == null) BluetoothAvailability.UNAVAILABLE else mapAdapterState(adapter.state)

    companion object {
        /**
         * Maps `BluetoothAdapter.STATE_*` to [BluetoothAvailability].
         *
         * @param state adapter state constant.
         * @return the corresponding availability.
         */
        fun mapAdapterState(state: Int): BluetoothAvailability = when (state) {
            BluetoothAdapter.STATE_ON -> BluetoothAvailability.ON
            BluetoothAdapter.STATE_TURNING_ON -> BluetoothAvailability.TURNING_ON
            BluetoothAdapter.STATE_TURNING_OFF -> BluetoothAvailability.TURNING_OFF
            else -> BluetoothAvailability.OFF
        }

        /**
         * Maps `BluetoothDevice.BOND_*` to [BondState].
         *
         * @param state bond state constant.
         * @return the corresponding [BondState].
         */
        fun mapBondState(state: Int): BondState = when (state) {
            BluetoothDevice.BOND_BONDED -> BondState.BONDED
            BluetoothDevice.BOND_BONDING -> BondState.BONDING
            else -> BondState.NONE
        }
    }
}
