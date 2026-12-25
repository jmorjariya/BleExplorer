# BLE Explorer (Android)

A Bluetooth Low Energy explorer for Android built with Kotlin, Jetpack Compose and Material 3.
It scans for peripherals, connects, browses GATT services, reads/writes characteristics,
subscribes to notifications and indications, talks to Nordic UART Service (NUS) devices
through a terminal, and runs Nordic Secure/Legacy DFU through the official Nordic library.

## Requirements

| Tool | Version |
|---|---|
| Android Studio | a release that supports AGP 9.5 |
| JDK | 17 or newer (built and tested with JDK 21) |
| Android SDK | Platform `android-37.2` (compileSdk 37, minor 2), Build-Tools 37.0.0 |
| Device | Android 8.0 (API 26) or newer with BLE hardware |

Toolchain: AGP 9.5.3 (built-in Kotlin), Gradle 9.9.4, Kotlin 2.4.21, KSP 2.3.16, Hilt 2.61,
Compose BOM 2026.12.00 (Material 3 1.5.0), Material 3 Adaptive 1.3.0, Navigation Compose 2.10.2,
Lifecycle 2.11.1, DataStore 1.3.0, kotlinx.serialization 1.13.0, Coroutines 1.11.0,
Nordic DFU 2.12.1. All versions live in `gradle/libs.versions.toml`.

Kotlin stays on 2.4.x because Hilt 2.61 cannot yet read Kotlin 2.5 metadata.

## Build and run

```bash
# Point the build at your SDK (Android Studio does this automatically)
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :app:assembleDebug           # debug APK -> app/build/outputs/apk/debug/
./gradlew :app:installDebug            # install on a connected device
./gradlew :app:testDebugUnitTest       # JVM unit tests + Robolectric Compose UI tests
./gradlew :app:connectedDebugAndroidTest  # on-device Compose tests (emulator is fine)
./gradlew :app:lintDebug
./gradlew :app:assembleRelease         # R8-minified release (sign it with your own key)
```

BLE itself cannot be exercised on the Android emulator; use a physical phone for real devices.

## Architecture

MVVM + Repository with unidirectional data flow.

```
presentation (Compose screens + ViewModels, StateFlow UI state, SharedFlow one-off events)
      │
domain (BleRepository interface, use cases: StartScan, Connect, Read, Write, Subscribe, ...)
      │
data   ├─ bluetooth  AndroidBleScanner, AndroidBleGattClient, BleOperationQueue, BleConnectionManager
       ├─ nordic     NordicUuidRegistry, NordicUartManager, NordicDfuManager, DfuService
       ├─ local      DevicePreferences (DataStore)
       └─ repository BleRepositoryImpl
core   (errors, logger, payload codec/limits, permissions, Bluetooth state, constants)
di     (Hilt modules)
```

Key design points:

- **GATT operation queue.** Android allows one outstanding GATT operation per connection.
  `BleOperationQueue` serialises every read, write, descriptor write, MTU, RSSI and connection-priority
  request behind a fair mutex, matches each callback to its request, and fails it with a typed
  timeout instead of hanging.
- **One GATT client per device.** `BleConnectionManager` keeps at most one `BluetoothGatt` per
  address, ignores duplicate connect requests, always closes the old client before reconnecting,
  and exposes `DeviceConnection` state through `StateFlow`
  (`DISCONNECTED → CONNECTING → CONNECTED → DISCOVERING_SERVICES → READY`, plus `DISCONNECTING`,
  `ERROR`). It retries GATT error 133 once, detects unexpected link loss, and optionally
  auto-reconnects with exponential back-off (1 s, 2 s, 4 s … capped at 30 s, 5 attempts).
- **Real notification setup.** Subscribing calls `setCharacteristicNotification` *and* writes the
  CCCD (0x2902) with the notify or indicate value. Success is reported only after the remote
  descriptor write succeeds; if it fails, local registration is rolled back.
- **Payload safety.** Hex input is validated (even length, hex digits only). Writes with response
  allow up to 512 bytes (long write); writes without response are limited to MTU − 3. Oversized
  payloads are rejected with a message, never truncated silently.
- **API levels.** Android 13+ value-returning callbacks and `writeCharacteristic(…, value, type)`
  are used where available, with the deprecated paths only on older releases. On Android 17
  (API 37) connections use `BluetoothGattConnectionSettings`.
- **Custom GATT layer instead of the Nordic Android BLE Library.** The spec asked for an explicit
  operation queue and state machine with full test coverage; writing it directly keeps every
  Android API call visible and testable with fakes. Nordic's DFU library *is* used, because DFU
  must not be re-implemented as raw characteristic writes.

## Features

- **Scanner:** start/stop, configurable timeout and scan mode, filters by name, MAC, service UUID,
  RSSI range and "Nordic only". Duplicates update in place (RSSI, last seen); stale devices are
  pruned. Handles scan failures, Android's 5-scans-per-30-s throttle, Bluetooth off and
  (on Android ≤ 11) location services off. Scanning stops when the app goes to the background.
- **Nordic detection** uses advertisement evidence only: Nordic service UUIDs (NUS, Secure/Legacy
  DFU, LBS, Thingy, SMP) or the Nordic company id 0x0059 in manufacturer data. Device names are
  never used.
- **Device details:** connection state, RSSI (on demand or periodic polling that stops on
  disconnect), MTU request with requested vs. negotiated value and usable payload, connection
  priority, bonding through Android's own pairing dialog, Device Information Service, raw
  advertisement.
- **GATT explorer:** expandable services and characteristics, human-readable names for SIG and
  Nordic UUIDs, property badges, only the operations the characteristic supports, value display
  in HEX / ASCII / UTF-8, history with timestamps, descriptor reads.
- **Terminal:** Nordic UART Service (auto-detected) or any notify + write characteristic pair,
  send/receive in HEX/ASCII/UTF-8, line endings, split-by-MTU or single write, timestamps,
  autoscroll, clear, copy, export to a file.
- **Nordic DFU:** pick a firmware `.zip`, run Secure or Legacy DFU through
  `no.nordicsemi.android:dfu` in a foreground service, with progress, abort and error reporting.
  This card only appears when the device advertises or exposes a DFU service.
- **Settings:** theme (system/light/dark), dynamic colour (off by default, so the app shows its
  own palette), reduce motion, scan/connection timeouts, scan mode, auto-reconnect, auto MTU
  request, RSSI polling interval, terminal defaults, diagnostic log viewer with export and clear.
- **Theme:** teal, blue and apricot palettes for light and dark in `ui/theme/Color.kt`, plus
  separate colours for connection states. Tests check that text stays readable (WCAG AA).
- **Adaptive UI:** bottom navigation on compact widths, navigation rail on medium, list-detail
  two-pane layout on expanded widths. Selection survives folding/unfolding and rotation.
- **Motion:** radar whose sweep lights up a blip per device, signal bars and gauge, a link between
  phone and device that shows the connection state, status ripples, list item placement, expanding
  service cards, wavy progress bars and screen transitions. With "Reduce motion" on, or
  animations turned off in Android's settings, only plain progress indicators still move.
- **Accessibility:** layouts rearrange for 200% text and 320 dp wide phones instead of cutting text
  off, and screen readers announce connection changes.

## Permissions

| Android | Requested at runtime | Notes |
|---|---|---|
| 12+ (API 31+) | `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT` | No location permission is requested. |
| 8–11 (API 26–30) | `ACCESS_FINE_LOCATION` | Required by Android to receive scan results; location services must be on. |
| 13+ | `POST_NOTIFICATIONS` | Only when starting DFU, for the progress notification. |

`BLUETOOTH_ADVERTISE` is not declared. The app shows a rationale before asking and links to
system settings when a permission is permanently denied. Because `neverForLocation` is set,
Android 12+ may filter some beacon advertisements from scan results; that is a platform rule.

## Testing

- **Unit tests (JVM):** payload codec and limits, permissions per API level, advertisement parser
  and Nordic evidence, GATT operation queue (ordering, timeouts, cancellation), connection
  manager (state machine, timeouts, 133 retry, link loss, auto-reconnect, CCCD success/failure and
  rollback, MTU, RSSI polling), repository (scan lifecycle, merge, throttle, Bluetooth off),
  Nordic UART manager, filters and scanner ViewModel. All BLE access goes through fakes in
  `app/src/test/.../fakes/Fakes.kt`; no hardware is needed.
- **Compose UI tests (Robolectric, JVM):** scanner screen states, filters and selection, GATT
  explorer actions and value formats, write validation, terminal send/receive, log export,
  settings, theme colours, reduced motion, large text, narrow screens, the on-screen keyboard, screen
  reader output and adaptive navigation at compact/medium/expanded sizes.
- **Instrumented tests:** `app/src/androidTest` with a Hilt test runner; run on any emulator.

## Hardware-dependent limitations

These paths call the real Android APIs but need a physical phone and peripheral to verify:

- Actual scanning, connecting, GATT reads/writes, notifications and indications against real devices.
- MTU negotiation results, connection priority effects and throughput vary by phone and peripheral.
- Bonding depends on the peripheral's security requirements and the system pairing dialog.
- DFU needs a Nordic device running a DFU bootloader and a matching firmware package.
- GATT error 133 and other vendor-specific stack behaviour can only be reproduced on hardware.
- MCUmgr/SMP (Zephyr/nRF Connect SDK) firmware updates are identified but not performed; that
  needs Nordic's separate `mcumgr-android` library.

## Security

No credentials, keys or endpoints are stored in the source. App data is excluded from backups.
Logs are kept in memory only (500 entries) unless you export them. The app never bypasses
Android's pairing flow.
