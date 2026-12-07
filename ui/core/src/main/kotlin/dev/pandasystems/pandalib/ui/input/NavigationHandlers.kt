package dev.pandasystems.pandalib.ui.input

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.HandlerEntry
import dev.pandasystems.pandalib.ui.dsl.LocalNavigationRegistry
import dev.pandasystems.pandalib.ui.dsl.UiScope

/**
 * Handles the "back" action (Mouse Button 4 or Alt+Left). The most recently composed enabled
 * handler wins, so nested menus/dialogs take priority over their parents.
 */
@Composable
fun UiScope.BackHandler(
	enabled: Boolean = true,
	onBack: () -> Unit
) {
	val registry = LocalNavigationRegistry.current
	val entry = remember(registry) { HandlerEntry(enabled, onBack) }
	SideEffect {
		entry.enabled = enabled
		entry.onTrigger = onBack
	}
	DisposableEffect(registry) {
		val unregister = registry.registerBack(entry)
		onDispose { unregister() }
	}
}

/**
 * Handles `Escape` before the screen clears focus or closes. Focused widgets that consume
 * Escape still take priority. The most recently composed enabled handler wins.
 */
@Composable
fun UiScope.CloseHandler(
	enabled: Boolean = true,
	onClose: () -> Unit
) {
	val registry = LocalNavigationRegistry.current
	val entry = remember(registry) { HandlerEntry(enabled, onClose) }
	SideEffect {
		entry.enabled = enabled
		entry.onTrigger = onClose
	}
	DisposableEffect(registry) {
		val unregister = registry.registerClose(entry)
		onDispose { unregister() }
	}
}

/** Dismisses a menu/dialog via either `Escape` or the back mouse button. */
@Composable
fun UiScope.DismissHandler(
	enabled: Boolean = true,
	onDismiss: () -> Unit
) {
	BackHandler(enabled, onDismiss)
	CloseHandler(enabled, onDismiss)
}
