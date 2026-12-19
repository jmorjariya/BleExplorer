package com.example.bleexplorer.presentation.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation Compose destinations, serialised with Kotlin Serialization. */
sealed interface Route {
    /** Scanner list with the device-details pane (list-detail on large screens). */
    @Serializable
    data object Devices : Route

    /** Full-screen GATT explorer for a device. */
    @Serializable
    data class Gatt(val address: String) : Route

    /** Terminal landing page listing connected devices. */
    @Serializable
    data object TerminalHome : Route

    /** Terminal for one device. */
    @Serializable
    data class Terminal(val address: String) : Route

    /** App settings. */
    @Serializable
    data object Settings : Route
}
