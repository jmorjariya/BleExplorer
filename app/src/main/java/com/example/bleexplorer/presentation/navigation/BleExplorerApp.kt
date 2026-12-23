package com.example.bleexplorer.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.bleexplorer.presentation.device.DeviceDetailsScreen
import com.example.bleexplorer.presentation.gatt.GattExplorerScreen
import com.example.bleexplorer.presentation.scanner.BleScannerScreen
import com.example.bleexplorer.presentation.scanner.BleScannerViewModel
import com.example.bleexplorer.presentation.settings.SettingsScreen
import com.example.bleexplorer.presentation.terminal.BleTerminalScreen
import com.example.bleexplorer.presentation.terminal.TerminalHomeScreen
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

/** A top-level destination shown in the navigation bar/rail. */
private data class TopLevel(
    val route: Route,
    val routeClass: KClass<*>,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val topLevelDestinations = listOf(
    TopLevel(Route.Devices, Route.Devices::class, "Devices", Icons.Filled.Bluetooth),
    TopLevel(Route.TerminalHome, Route.TerminalHome::class, "Terminal", Icons.Filled.Terminal),
    TopLevel(Route.Settings, Route.Settings::class, "Settings", Icons.Filled.Settings),
)

/**
 * Root composable.
 *
 * [NavigationSuiteScaffold] picks the navigation component from the current window size
 * class: a bottom bar on compact widths, a navigation rail on medium and expanded widths.
 * Inside the Devices destination a list-detail scaffold shows one or two panes depending on
 * the window and fold posture (hinges are avoided automatically). All of this is
 * recalculated when the window changes size (rotation, folding, multi-window) while the
 * selected device and connections, which live outside the composition, are preserved.
 */
@Composable
fun BleExplorerApp() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            topLevelDestinations.forEach { top ->
                val selected =
                    destination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true ||
                            (top.route == Route.TerminalHome && destination?.hasRoute(Route.Terminal::class) == true) ||
                            (top.route == Route.Devices && destination?.hasRoute(Route.Gatt::class) == true)
                item(
                    selected = selected,
                    onClick = { navController.navigateTopLevel(top.route) },
                    icon = { Icon(top.icon, contentDescription = null) },
                    label = { Text(top.label) },
                )
            }
        },
    ) {
        AppNavHost(navController)
    }
}

/**
 * Navigates to a top-level destination, keeping one copy of each on the back stack and
 * restoring its previous state.
 *
 * @param route the destination.
 */
private fun NavHostController.navigateTopLevel(route: Route) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Navigation graph with fade/slide transitions (instant when reduced motion is on).
 *
 * @param navController controller.
 */
@Composable
private fun AppNavHost(navController: NavHostController) {
    val reduced = LocalReducedMotion.current
    val enter: AnimatedContentTransitionScope<*>.() -> EnterTransition = {
        if (reduced) EnterTransition.None else fadeIn(tween(220)) + slideIntoContainer(
            AnimatedContentTransitionScope.SlideDirection.Start,
            tween(220)
        ) { it / 8 }
    }
    val exit: AnimatedContentTransitionScope<*>.() -> ExitTransition = {
        if (reduced) ExitTransition.None else fadeOut(tween(180))
    }
    val popEnter: AnimatedContentTransitionScope<*>.() -> EnterTransition =
        { if (reduced) EnterTransition.None else fadeIn(tween(220)) }
    val popExit: AnimatedContentTransitionScope<*>.() -> ExitTransition = {
        if (reduced) ExitTransition.None else fadeOut(tween(180)) + slideOutOfContainer(
            AnimatedContentTransitionScope.SlideDirection.End,
            tween(220)
        ) { it / 8 }
    }
    NavHost(
        navController = navController,
        startDestination = Route.Devices,
        enterTransition = { enter() },
        exitTransition = { exit() },
        popEnterTransition = { popEnter() },
        popExitTransition = { popExit() },
    ) {
        composable<Route.Devices> {
            DevicesListDetail(
                onOpenGatt = { navController.navigate(Route.Gatt(it)) },
                onOpenTerminal = { navController.navigate(Route.Terminal(it)) },
            )
        }
        composable<Route.Gatt> { entry ->
            GattExplorerScreen(
                address = entry.toRoute<Route.Gatt>().address,
                onBack = { navController.popBackStack() })
        }
        composable<Route.TerminalHome> {
            TerminalHomeScreen(onOpen = { navController.navigate(Route.Terminal(it)) })
        }
        composable<Route.Terminal> { entry ->
            BleTerminalScreen(
                address = entry.toRoute<Route.Terminal>().address,
                onBack = { navController.popBackStack() })
        }
        composable<Route.Settings> { SettingsScreen() }
    }
}

/**
 * Scanner list and device details arranged by [NavigableListDetailPaneScaffold].
 *
 * Compact: one pane at a time; selecting a device navigates to the detail pane and system
 * back returns to the list. Expanded (or an unfolded foldable): both panes side by side.
 * The navigator's state is saveable, so the selected device survives rotation and
 * fold/unfold.
 *
 * @param onOpenGatt opens the full-screen GATT explorer.
 * @param onOpenTerminal opens the terminal.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun DevicesListDetail(onOpenGatt: (String) -> Unit, onOpenTerminal: (String) -> Unit) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    val scannerViewModel = hiltViewModel<BleScannerViewModel>()
    val selected =
        navigator.currentDestination?.takeIf { it.pane == ListDetailPaneScaffoldRole.Detail }?.contentKey
    val listVisible =
        navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded
    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                BleScannerScreen(
                    viewModel = scannerViewModel,
                    selectedAddress = selected,
                    onDeviceClick = { address ->
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                address
                            )
                        }
                    },
                )
            }
        },
        detailPane = {
            AnimatedPane {
                if (selected != null) {
                    DeviceDetailsScreen(
                        address = selected,
                        showBack = !listVisible,
                        onBack = { scope.launch { navigator.navigateBack() } },
                        onOpenGatt = onOpenGatt,
                        onOpenTerminal = onOpenTerminal,
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            Icons.Filled.TouchApp,
                            "Select a device",
                            "Choose a device from the list to see its details and GATT services."
                        )
                    }
                }
            }
        },
    )
}
