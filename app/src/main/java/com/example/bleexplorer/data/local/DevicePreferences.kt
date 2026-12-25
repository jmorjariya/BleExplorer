package com.example.bleexplorer.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.data.bluetooth.ScanMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** App colour theme preference. */
enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Bytes appended to text sent from the terminal. */
enum class LineEnding(val label: String, val bytes: ByteArray) {
    NONE("None", byteArrayOf()),
    LF("LF (\\n)", byteArrayOf(0x0A)),
    CR("CR (\\r)", byteArrayOf(0x0D)),
    CRLF("CR+LF", byteArrayOf(0x0D, 0x0A)),
}

/** How terminal messages longer than one packet are handled. */
enum class PacketMode(val label: String) {
    /** Split into MTU-sized packets and send them in order. */
    SPLIT_BY_MTU("Split into MTU-sized packets"),

    /** Send as a single write; refuse messages that do not fit (never truncate). */
    SINGLE_WRITE("Single write (reject if too long)"),
}

/**
 * All user-configurable settings.
 *
 * @property themeMode light, dark or follow system.
 * @property dynamicColor replace the brand palette with Material You wallpaper colours on
 *   Android 12+.
 * @property reduceMotion disable decorative animations (also honoured when the system
 *   animator scale is 0).
 * @property scanTimeoutSeconds automatic scan stop, 0 = never.
 * @property scanMode scan duty cycle.
 * @property connectionTimeoutSeconds time allowed for a connection to come up.
 * @property autoReconnect reconnect after unexpected disconnections.
 * @property autoRequestMtu request the maximum MTU after connecting.
 * @property rssiPollingMillis interval for periodic RSSI reads.
 * @property terminalFormat default terminal data format.
 * @property lineEnding appended to terminal text messages.
 * @property packetMode terminal packet handling.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val reduceMotion: Boolean = false,
    val scanTimeoutSeconds: Int = 30,
    val scanMode: ScanMode = ScanMode.LOW_LATENCY,
    val connectionTimeoutSeconds: Int = 15,
    val autoReconnect: Boolean = false,
    val autoRequestMtu: Boolean = true,
    val rssiPollingMillis: Long = 1_000L,
    val terminalFormat: DataFormat = DataFormat.UTF8,
    val lineEnding: LineEnding = LineEnding.NONE,
    val packetMode: PacketMode = PacketMode.SPLIT_BY_MTU,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ble_explorer_settings")

/**
 * Persists [AppSettings] with Jetpack DataStore (Preferences).
 *
 * DataStore performs I/O on its own dispatcher and exposes a cold [Flow], so reading
 * settings never blocks the UI thread. Unknown enum names (e.g. after a downgrade) fall back
 * to defaults instead of crashing.
 */
@Singleton
class DevicePreferences @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val SCAN_TIMEOUT = intPreferencesKey("scan_timeout_s")
        val SCAN_MODE = stringPreferencesKey("scan_mode")
        val CONNECT_TIMEOUT = intPreferencesKey("connect_timeout_s")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val AUTO_MTU = booleanPreferencesKey("auto_mtu")
        val RSSI_POLL = longPreferencesKey("rssi_poll_ms")
        val TERMINAL_FORMAT = stringPreferencesKey("terminal_format")
        val LINE_ENDING = stringPreferencesKey("line_ending")
        val PACKET_MODE = stringPreferencesKey("packet_mode")
        val PERMISSIONS_REQUESTED = booleanPreferencesKey("permissions_requested")
    }

    /** Current settings, emitting on every change. */
    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { it.toSettings() }

    /** Whether BLE permissions were ever requested (needed to detect "permanently denied"). */
    val permissionsRequested: Flow<Boolean> =
        context.settingsDataStore.data.map { it[Keys.PERMISSIONS_REQUESTED] ?: false }

    /**
     * Returns the current settings once.
     *
     * @return the stored settings or defaults.
     */
    suspend fun current(): AppSettings = settings.first()

    /**
     * Atomically transforms and stores settings.
     *
     * @param transform maps the current settings to new ones.
     */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[Keys.THEME] = next.themeMode.name
            prefs[Keys.DYNAMIC] = next.dynamicColor
            prefs[Keys.REDUCE_MOTION] = next.reduceMotion
            prefs[Keys.SCAN_TIMEOUT] = next.scanTimeoutSeconds
            prefs[Keys.SCAN_MODE] = next.scanMode.name
            prefs[Keys.CONNECT_TIMEOUT] = next.connectionTimeoutSeconds
            prefs[Keys.AUTO_RECONNECT] = next.autoReconnect
            prefs[Keys.AUTO_MTU] = next.autoRequestMtu
            prefs[Keys.RSSI_POLL] = next.rssiPollingMillis
            prefs[Keys.TERMINAL_FORMAT] = next.terminalFormat.name
            prefs[Keys.LINE_ENDING] = next.lineEnding.name
            prefs[Keys.PACKET_MODE] = next.packetMode.name
        }
    }

    /** Records that the BLE permission dialog has been shown at least once. */
    suspend fun markPermissionsRequested() {
        context.settingsDataStore.edit { it[Keys.PERMISSIONS_REQUESTED] = true }
    }

    /** Maps stored preferences to [AppSettings], using defaults for missing values. */
    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = enumOr(this[Keys.THEME], d.themeMode),
            dynamicColor = this[Keys.DYNAMIC] ?: d.dynamicColor,
            reduceMotion = this[Keys.REDUCE_MOTION] ?: d.reduceMotion,
            scanTimeoutSeconds = this[Keys.SCAN_TIMEOUT] ?: d.scanTimeoutSeconds,
            scanMode = enumOr(this[Keys.SCAN_MODE], d.scanMode),
            connectionTimeoutSeconds = this[Keys.CONNECT_TIMEOUT] ?: d.connectionTimeoutSeconds,
            autoReconnect = this[Keys.AUTO_RECONNECT] ?: d.autoReconnect,
            autoRequestMtu = this[Keys.AUTO_MTU] ?: d.autoRequestMtu,
            rssiPollingMillis = this[Keys.RSSI_POLL] ?: d.rssiPollingMillis,
            terminalFormat = enumOr(this[Keys.TERMINAL_FORMAT], d.terminalFormat),
            lineEnding = enumOr(this[Keys.LINE_ENDING], d.lineEnding),
            packetMode = enumOr(this[Keys.PACKET_MODE], d.packetMode),
        )
    }

    /** Parses an enum name, falling back to [default] for null or unknown values. */
    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
