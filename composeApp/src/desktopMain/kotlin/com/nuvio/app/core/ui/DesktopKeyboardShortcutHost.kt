package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import java.awt.AWTEvent
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent

private const val ESCAPE_DEBOUNCE_MS = 300L
private const val MIDDLE_BACK_DEBOUNCE_MS = 300L

/**
 * Installs the desktop Escape shortcut and gives keyboard focus an entry point on app start.
 *
 * Without an initial focus target Compose Desktop has nothing to deliver arrow keys to, so the
 * first press would be dropped. Focusing the first available target on start is what makes the
 * screen keyboard-reachable without an extra press.
 */
@Composable
internal fun DesktopKeyboardShortcutHost() {
    val focusManager = LocalFocusManager.current
    val focusManagerState = rememberUpdatedState(focusManager)

    DisposableEffect(Unit) {
        var lastEscapeAtMs = 0L
        var lastMiddleBackAtMs = 0L
        val dispatcher = KeyEventDispatcher { event: KeyEvent ->
            if (event.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
            if (event.keyCode != KeyEvent.VK_ESCAPE) return@KeyEventDispatcher false
            // IR remotes and held gamepad buttons repeat Esc; navigating twice would skip a
            // screen, so swallow presses inside the debounce window.
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastEscapeAtMs < ESCAPE_DEBOUNCE_MS) return@KeyEventDispatcher true
            lastEscapeAtMs = nowMs
            val back = DesktopEscapeShortcut.onBack ?: return@KeyEventDispatcher false
            // Run the handler after the current key dispatch finishes. Acting inside the AWT
            // dispatcher could dispose the focused popup's root while Compose was still handling
            // the key ("RootNodeOwner is already disposed").
            javax.swing.SwingUtilities.invokeLater { back() }
            true
        }
        val mouseListener = AWTEventListener { awtEvent ->
            val event = awtEvent as? MouseEvent ?: return@AWTEventListener
            if (event.id != MouseEvent.MOUSE_PRESSED || event.button != MouseEvent.BUTTON2) return@AWTEventListener
            val sourceName = event.component?.javaClass?.name.orEmpty()
            if (sourceName.contains("cef", ignoreCase = true) || sourceName.contains("jxbrowser", ignoreCase = true)) return@AWTEventListener
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastMiddleBackAtMs < MIDDLE_BACK_DEBOUNCE_MS) return@AWTEventListener
            val back = DesktopEscapeShortcut.onBack ?: return@AWTEventListener
            lastMiddleBackAtMs = nowMs
            javax.swing.SwingUtilities.invokeLater { back() }
        }
        KeyboardFocusManager.getCurrentKeyboardFocusManager()
            .addKeyEventDispatcher(dispatcher)
        Toolkit.getDefaultToolkit().addAWTEventListener(mouseListener, AWTEvent.MOUSE_EVENT_MASK)

        focusManagerState.value.moveFocus(FocusDirection.Next)

        onDispose {
            KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .removeKeyEventDispatcher(dispatcher)
            Toolkit.getDefaultToolkit().removeAWTEventListener(mouseListener)
        }
    }
}