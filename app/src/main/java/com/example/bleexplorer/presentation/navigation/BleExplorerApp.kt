package com.example.bleexplorer.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fitInside
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.WindowInsetsRulers
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.window.core.layout.WindowSizeClass.Companion.HEIGHT_DP_MEDIUM_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import com.example.bleexplorer.presentation.device.DeviceDetailsScreen
import com.example.bleexplorer.presentation.gatt.GattExplorerScreen
import com.example.bleexplorer.presentation.scanner.BleScannerScreen
import com.example.bleexplorer.presentation.scanner.BleScannerViewModel
import com.example.bleexplorer.presentation.settings.SettingsScreen
import com.example.bleexplorer.presentation.terminal.BleTerminalScreen
import com.example.bleexplorer.presentation.terminal.TerminalHomeScreen
import kotlin.reflect.KClass

/** Size of the selected navigation icon relative to the others. */
private const val SELECTED_ICON_SCALE = 1.15f

/** Screens slide by this fraction of their width when opening something. */
private const val SLIDE_FRACTION = 6

/** Starting size of a tab as it fades in. */
private const val TAB_SCALE = 0.97f

/** A top-level destination shown in the navigation bar/rail. */
internal data class TopLevel(
    val route: Route,
    val routeClass: KClass<*>,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevel(
        Route.Devices,
        Route.Devices::class,
        "Devices",
        Icons.Outlined.Sensors,
        Icons.Filled.Sensors
    ),
    TopLevel(
        Route.TerminalHome,
        Route.TerminalHome::class,
        "Terminal",
        Icons.Outlined.Terminal,
        Icons.Filled.Terminal
    ),
    TopLevel(
        Route.Settings,
        Route.Settings::class,
        "Settings",
        Icons.Outlined.Settings,
        Icons.Filled.Settings
    ),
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
    AppShell(
        isSelected = { top ->
            destination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true ||
                    (top.route == Route.TerminalHome && destination?.hasRoute(Route.Terminal::class) == true) ||
                    (top.route == Route.Devices && destination?.hasRoute(Route.Gatt::class) == true)
        },
        onSelect = { navController.navigateTopLevel(it.route) },
    ) { AppNavHost(navController) }
}

/**
 * Navigation bar or rail with the current screen next to it. The screen ends where the keyboard
 * begins.
 *
 * @param isSelected whether a destination is the current one.
 * @param onSelect opens a destination.
 * @param content the current screen.
 */
@Composable
internal fun AppShell(
    isSelected: (TopLevel) -> Boolean,
    onSelect: (TopLevel) -> Unit,
    content: @Composable () -> Unit,
) {
    NavigationSuiteScaffold(
        layoutType = navigationType(),
        navigationSuiteItems = {
            topLevelDestinations.forEach { top ->
                val selected = isSelected(top)
                item(
                    selected = selected,
                    onClick = { onSelect(top) },
                    icon = { NavigationIcon(top, selected) },
                    label = { Text(top.label) },
                )
            }
        },
    ) {
        // Kept outside the screens, because fitInside would also squeeze them by the distance
        // they still have to slide in from the side.
        Box(
            Modifier
                .fillMaxSize()
                .fitInside(WindowInsetsRulers.Ime.current),
        ) { content() }
    }
}

/**
 * Places the navigation below the screen in narrow windows and beside it in wide ones. The default
 * also has it below on a phone held sideways, where it would take a quarter of the height.
 */
@Composable
private fun navigationType(): NavigationSuiteType {
    val info = currentWindowAdaptiveInfoV2()
    val isSidewaysPhone = with(info.windowSizeClass) {
        isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND) &&
                !isHeightAtLeastBreakpoint(HEIGHT_DP_MEDIUM_LOWER_BOUND)
    }
    return if (isSidewaysPhone) {
        NavigationSuiteType.NavigationRail
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(info)
    }
}

/**
 * Navigation icon that fills in and springs up a little when selected.
 *
 * @param destination the destination.
 * @param selected whether it is the current one.
 */
@Composable
private fun NavigationIcon(destination: TopLevel, selected: Boolean) {
    val scale = animateFloatAsState(
        targetValue = if (selected) SELECTED_ICON_SCALE else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "navigationIcon",
    )
    Icon(
        if (selected) destination.selectedIcon else destination.icon,
        contentDescription = null,
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
    )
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

/** `true` when both screens are tabs, which sit side by side rather than on top of each other. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    listOf(initialState, targetState).all { entry ->
        topLevelDestinations.any { entry.destination.hasRoute(it.routeClass) }
    }

/**
 * Navigation graph. Opening a screen slides it in and going back slides it out again, while
 * tabs fade through. The specs come from the theme, so they are instant with reduced motion.
 *
 * @param navController controller.
 */
@Composable
private fun AppNavHost(navController: NavHostController) {
    val motion = MaterialTheme.motionScheme
    val slide = motion.defaultSpatialSpec<IntOffset>()
    val scale = motion.defaultSpatialSpec<Float>()
    val fade = motion.defaultEffectsSpec<Float>()
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.(SlideDirection) -> EnterTransition =
        { direction ->
            fadeIn(fade) + if (isTabSwitch()) {
                scaleIn(scale, TAB_SCALE)
            } else {
                slideIntoContainer(direction, slide) { it / SLIDE_FRACTION }
            }
        }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.(SlideDirection) -> ExitTransition =
        { direction ->
            if (isTabSwitch()) {
                fadeOut(fade)
            } else {
                fadeOut(fade) + slideOutOfContainer(direction, slide) { it / SLIDE_FRACTION }
            }
        }
    NavHost(
        navController = navController,
        startDestination = Route.Devices,
        enterTransition = { enter(SlideDirection.Start) },
        exitTransition = { exit(SlideDirection.Start) },
        popEnterTransition = { enter(SlideDirection.End) },
        popExitTransition = { exit(SlideDirection.End) },
    ) { appRoutes(navController) }
}

/**
 * All destinations.
 *
 * @param navController opens and closes the screens on top of a tab.
 */
private fun NavGraphBuilder.appRoutes(navController: NavHostController) {
    composable<Route.Devices> {
        DevicesListDetail(
            onOpenGatt = { navController.navigate(Route.Gatt(it)) },
            onOpenTerminal = { navController.navigate(Route.Terminal(it)) },
        )
    }
    composable<Route.Gatt> { entry ->
        GattExplorerScreen(
            address = entry.toRoute<Route.Gatt>().address,
            onBack = { navController.popBackStack() },
        )
    }
    composable<Route.TerminalHome> {
        TerminalHomeScreen(onOpen = { navController.navigate(Route.Terminal(it)) })
    }
    composable<Route.Terminal> { entry ->
        BleTerminalScreen(
            address = entry.toRoute<Route.Terminal>().address,
            onBack = { navController.popBackStack() },
        )
    }
    composable<Route.Settings> { SettingsScreen() }
}

/**
 * Scanner list and device details.
 *
 * @param onOpenGatt opens the full-screen GATT explorer.
 * @param onOpenTerminal opens the terminal.
 */
@Composable
private fun DevicesListDetail(onOpenGatt: (String) -> Unit, onOpenTerminal: (String) -> Unit) {
    val scannerViewModel = hiltViewModel<BleScannerViewModel>()
    DevicePanes(
        list = { selected, onOpen ->
            BleScannerScreen(
                viewModel = scannerViewModel,
                selectedAddress = selected,
                onDeviceClick = onOpen,
            )
        },
        details = { address, showBack, onBack ->
            DeviceDetailsScreen(
                address = address,
                showBack = showBack,
                onBack = onBack,
                onOpenGatt = onOpenGatt,
                onOpenTerminal = onOpenTerminal,
            )
        },
    )
}
