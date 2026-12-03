package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.bridge.DesktopLibraryState
import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.AppModeOverride
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.components.AmbientHeroBackdrop
import dev.tortugas.artemis.desktop.ui.components.DesktopEmptyState
import dev.tortugas.artemis.desktop.ui.components.DesktopErrorBanner
import dev.tortugas.artemis.desktop.ui.components.FloatingHostRail
import dev.tortugas.artemis.desktop.ui.components.GamepadGlyphBar
import dev.tortugas.artemis.desktop.ui.components.PosterAppCard

@Composable
fun LibraryScreen(
    libraryState: DesktopLibraryState, devicesState: ConnectedDevicesState, prefs: DesktopPreferences,
    searchQuery: String, searchFocusRequester: FocusRequester, onSearchQueryChange: (String) -> Unit,
    onSelectHost: (HostSummary) -> Unit, onRefreshHost: (HostSummary) -> Unit, onPairHost: (HostSummary) -> Unit,
    onWakeHost: (HostSummary) -> Unit, onOpenAddHost: () -> Unit, onOpenSettings: () -> Unit,
    onLaunchApp: (AppEntry, LaunchModeHint, WindowMode?) -> Unit, onQuitRunningApp: (HostSummary) -> Unit,
    onSetAppOverride: (AppEntry, AppModeOverride) -> Unit,
    onCycleAppMode: (AppEntry) -> Unit = {},
    onDismissError: () -> Unit
) {
    val selectedHost = libraryState.hosts.firstOrNull { it.uuid == libraryState.selectedHostUuid }
    val allApps = selectedHost?.let { libraryState.appsByHost[it.uuid] }.orEmpty()
    val filteredApps = remember(allApps, searchQuery) {
        if (searchQuery.isBlank()) allApps else allApps.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val gamepadActive = devicesState.activeSource == ActiveInputSource.GAMEPAD
    var railExpandedManual by remember { mutableStateOf(true) }
    var contextMenuApp by remember { mutableStateOf<AppEntry?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val railExpanded = railExpandedManual && maxWidth >= 860.dp && !gamepadActive
        AmbientHeroBackdrop(modifier = Modifier.fillMaxSize())

        Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FloatingHostRail(
                hosts = libraryState.hosts, selectedHostUuid = libraryState.selectedHostUuid, expanded = railExpanded,
                onSelectHost = onSelectHost, onPairHost = onPairHost, onWakeHost = onWakeHost,
                onAddHost = onOpenAddHost, onToggleExpand = { railExpandedManual = !railExpandedManual },
                modifier = Modifier.fillMaxHeight()
            )
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LibraryTopToolbar(searchQuery, searchFocusRequester, devicesState, onSearchQueryChange, { selectedHost?.let(onRefreshHost) }, onOpenSettings)
                libraryState.error?.let { DesktopErrorBanner(it, { selectedHost?.let(onRefreshHost) }, onDismissError) }
                LibraryHeroStrip(selectedHost, allApps, { onLaunchApp(it, LaunchModeHint.DESKTOP, null) }, { onLaunchApp(it, LaunchModeHint.AUTO, null) }, { selectedHost?.let(onQuitRunningApp) })

                when {
                    selectedHost == null -> DesktopEmptyState("No Gaming PCs Found Yet", "Scanning LAN/Tailscale, or add your Vibepollo/Apollo host manually.", "Add Host", onOpenAddHost, Modifier.fillMaxWidth())
                    !selectedHost.pairState -> DesktopEmptyState("${selectedHost.name} Needs Pairing", "Pair via PIN or Vibepollo/Apollo OTP to unlock your apps.", "Pair Now", { onPairHost(selectedHost) }, Modifier.fillMaxWidth())
                    selectedHost.connectionState == HostConnectionState.OFFLINE -> DesktopEmptyState("${selectedHost.name} is Offline", "Wake the PC with Wake-on-LAN or check network connectivity.", "Send Wake-on-LAN", { onWakeHost(selectedHost) }, Modifier.fillMaxWidth())
                    filteredApps.isEmpty() -> DesktopEmptyState("No Matching Apps", "Adjust search or refresh apps from ${selectedHost.name}.", "Refresh Apps", { onRefreshHost(selectedHost) }, Modifier.fillMaxWidth())
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 210.dp),
                            contentPadding = PaddingValues(bottom = if (gamepadActive) 56.dp else 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredApps, key = { "${it.hostUuid}:${it.appId}" }) { app ->
                                Box {
                                    PosterAppCard(
                                        app = app, resolvedMode = prefs.resolveInputMode(app), gamepadActive = gamepadActive,
                                        onLaunchDefault = { onLaunchApp(app, LaunchModeHint.AUTO, null) },
                                        onLaunchDesktop = { onLaunchApp(app, LaunchModeHint.DESKTOP, null) },
                                        onLaunchWindowed = { onLaunchApp(app, LaunchModeHint.AUTO, WindowMode.WINDOWED) },
                                        onOpenContextMenu = { contextMenuApp = app },
                                        onCycleMode = { onCycleAppMode(app) }
                                    )
                                    DropdownMenu(expanded = contextMenuApp == app, onDismissRequest = { contextMenuApp = null }) {
                                        DropdownMenuItem(text = { Text("Launch (Auto Mode)") }, onClick = { contextMenuApp = null; onLaunchApp(app, LaunchModeHint.AUTO, null) })
                                        DropdownMenuItem(text = { Text("Launch in Desktop Mode") }, onClick = { contextMenuApp = null; onLaunchApp(app, LaunchModeHint.DESKTOP, null) })
                                        DropdownMenuItem(text = { Text("Launch in Gaming Mode") }, onClick = { contextMenuApp = null; onLaunchApp(app, LaunchModeHint.GAMING, null) })
                                        DropdownMenuItem(text = { Text("Launch Windowed") }, onClick = { contextMenuApp = null; onLaunchApp(app, LaunchModeHint.AUTO, WindowMode.WINDOWED) })
                                        DropdownMenuItem(text = { Text("Always Use Desktop Mode") }, onClick = { contextMenuApp = null; onSetAppOverride(app, AppModeOverride.DESKTOP) })
                                        DropdownMenuItem(text = { Text("Always Use Gaming Mode") }, onClick = { contextMenuApp = null; onSetAppOverride(app, AppModeOverride.GAMING) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        GamepadGlyphBar(visible = gamepadActive, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
    }
}
