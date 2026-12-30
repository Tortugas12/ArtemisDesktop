package dev.tortugas.artemis.desktop.ui

import dev.tortugas.artemis.desktop.domain.DesktopPreferences

/** Puts one settings tab back to its defaults and leaves the others alone. */
internal fun DesktopPreferences.withTabDefaults(tab: SettingsTab): DesktopPreferences {
    val def = DesktopPreferences.snapdragonDefaults()
    return when (tab) {
        SettingsTab.DISPLAY -> copy(
            windowMode = def.windowMode, useVirtualDisplay = def.useVirtualDisplay,
            displayPreset = def.displayPreset, preferredRefreshRate = def.preferredRefreshRate,
            aspectRatio = def.aspectRatio,
            fullscreenScalingStrategy = def.fullscreenScalingStrategy,
            fullscreenIntegerScale = def.fullscreenIntegerScale,
            fullscreenNativeDpiPercent = def.fullscreenNativeDpiPercent,
            windowedScalingStrategy = def.windowedScalingStrategy,
            windowedIntegerScale = def.windowedIntegerScale,
            windowedNativeDpiPercent = def.windowedNativeDpiPercent,
            autoResizeOnWindowChange = def.autoResizeOnWindowChange,
            savedWindow = null
        )
        SettingsTab.INPUT -> copy(
            defaultDesktopAppMode = def.defaultDesktopAppMode, defaultGameMode = def.defaultGameMode,
            trackpadSensitivity = def.trackpadSensitivity, naturalScroll = def.naturalScroll,
            cursorBehavior = def.cursorBehavior, clickToRecapturePointer = def.clickToRecapturePointer,
            gamepadRumbleEnabled = def.gamepadRumbleEnabled, multiControllerEnabled = def.multiControllerEnabled
        )
        SettingsTab.VIDEO -> copy(
            videoCodec = def.videoCodec, qualcommUllDecoder = def.qualcommUllDecoder,
            hdr10BitEnabled = def.hdr10BitEnabled, bitrateMbps = def.bitrateMbps,
            audioConfig = def.audioConfig, muteWhenUnfocused = def.muteWhenUnfocused,
            reduceQualityOnMetered = def.reduceQualityOnMetered
        )
        SettingsTab.REMOTE -> copy(
            clipboardSyncEnabled = def.clipboardSyncEnabled,
            showShortcutHintsOnStart = def.showShortcutHintsOnStart
        )
        SettingsTab.INTEGRATIONS -> copy(
            returnToCallerOnExit = def.returnToCallerOnExit, autoWakeOnDeepLink = def.autoWakeOnDeepLink
        )
    }
}
