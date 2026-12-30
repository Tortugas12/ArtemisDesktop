package dev.tortugas.artemis.desktop.bridge

import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy

interface DesktopOverlayCallbacks {
    fun onToggleInputMode()
    fun onToggleWindowMode()
    fun onToggleInputGrab()
    fun onToggleStatsHud()
    fun onToggleQuickMenu(open: Boolean)
    fun onSendCtrlAltDel()
    fun onSendWinKey()
    fun onSyncClipboardFromHost()
    fun onSyncClipboardToHost()
    fun onExecServerCommand(cmdId: Int)
    fun onDisconnect(quitHostApp: Boolean)
    fun onResizeNow(width: Int, height: Int)
    fun onSaveSizeForNextLaunch(width: Int, height: Int)
    fun onDismissResizePrompt()
    fun onDismissCommandIsland()
    fun onSetScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int)
    fun onSetNativeDpiPercent(dpiPercent: Int)
    fun onSetAspectRatio(aspectRatio: AspectRatioMode)
}
