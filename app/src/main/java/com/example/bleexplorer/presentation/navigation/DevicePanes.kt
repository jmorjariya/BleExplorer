package com.example.bleexplorer.presentation.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import com.example.bleexplorer.ui.components.CenteredScreen
import com.example.bleexplorer.ui.components.EmptyState
import kotlinx.coroutines.launch

/**
 * A device list and the chosen device, arranged by [NavigableListDetailPaneScaffold].
 *
 * Compact: one pane at a time; selecting a device navigates to the detail pane and system
 * back returns to the list. Expanded (or an unfolded foldable): both panes side by side.
 * The navigator's state is saveable, so the selected device survives rotation and
 * fold/unfold.
 *
 * @param list the list. Gets the chosen address and a callback that opens a device.
 * @param details one device. Gets its address, whether to offer a way back, and that way back.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun DevicePanes(
    list: @Composable (selected: String?, onOpen: (String) -> Unit) -> Unit,
    details: @Composable (address: String, showBack: Boolean, onBack: () -> Unit) -> Unit,
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>(paneDirective())
    val scope = rememberCoroutineScope()
    val selected =
        navigator.currentDestination?.takeIf { it.pane == ListDetailPaneScaffoldRole.Detail }?.contentKey
    val listVisible =
        navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded
    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                list(selected) { address ->
                    scope.launch {
                        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, address)
                    }
                }
            }
        },
        detailPane = {
            AnimatedPane {
                if (selected == null) {
                    NothingSelected()
                } else {
                    // Another device starts at the top, not where the last one was scrolled to.
                    key(selected) {
                        details(selected, !listVisible) { scope.launch { navigator.navigateBack() } }
                    }
                }
            }
        },
    )
}

/**
 * Arranges the panes like the default, but leaves the focus alone when one is opened. The default
 * moves it into the opened pane, where it lands in a text field: the details of a connected device
 * would scroll down to it and bring up the keyboard.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun paneDirective(): PaneScaffoldDirective =
    calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2()).run {
        // Spelled out, because copy() has no parameter for the focus.
        PaneScaffoldDirective(
            maxHorizontalPartitions = maxHorizontalPartitions,
            horizontalPartitionSpacerSize = horizontalPartitionSpacerSize,
            maxVerticalPartitions = maxVerticalPartitions,
            verticalPartitionSpacerSize = verticalPartitionSpacerSize,
            defaultPanePreferredWidth = defaultPanePreferredWidth,
            defaultPanePreferredHeight = defaultPanePreferredHeight,
            excludedBounds = excludedBounds,
            shouldAutoFocusCurrentDestination = false,
        )
    }

/** Fills the detail pane until a device is chosen. */
@Composable
private fun NothingSelected() = CenteredScreen {
    EmptyState(
        Icons.Filled.TouchApp,
        "Select a device",
        "Choose a device from the list to see its details and GATT services.",
    )
}
