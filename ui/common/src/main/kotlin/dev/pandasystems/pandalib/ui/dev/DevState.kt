package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.surface.UiReloadRegistry

/** Toggles behind the dev menu. Observable, so the menu recomposes when they change. */
internal object DevState {
	/** Reload on class changes. When off, builds are ignored. */
	@Volatile
	var autoReload: Boolean = true

	var inspect: Boolean by mutableStateOf(false)
		private set

	var showBounds: Boolean by mutableStateOf(false)
		private set

	fun toggleInspect(value: Boolean) {
		inspect = value
		updateCapture()
	}

	fun toggleShowBounds(value: Boolean) {
		showBounds = value
		updateCapture()
	}

	/** Source locations are only recorded while a tool that needs them is on. */
	private fun updateCapture() {
		val want = inspect || showBounds
		if (want != SourceTrace.capturing) {
			SourceTrace.capturing = want
			// Existing nodes were built without locations; rebuild them once so they get some.
			if (want) UiReloadRegistry.refreshAll()
		}
	}
}
