package dev.pandasystems.pandalib.ui.surface

import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/** A UI surface (screen or HUD) whose composition the dev tools can refresh or restart. */
interface ReloadableUiSurface {
	/** Re-runs the UI code in place, keeping all state. This is what a HotSwap reload uses. */
	fun refreshComposition()

	/** Throws the composition away and builds a new one, optionally carrying `remember`ed values over. */
	fun restartComposition(keepState: Boolean)
}

object UiReloadRegistry {
	private val surfaces = CopyOnWriteArrayList<WeakReference<ReloadableUiSurface>>()

	fun register(surface: ReloadableUiSurface) {
		surfaces.removeIf { it.get() == null }
		surfaces.add(WeakReference(surface))
	}

	fun refreshAll() = forEachSurface { it.refreshComposition() }

	fun restartAll(keepState: Boolean) = forEachSurface { it.restartComposition(keepState) }

	private inline fun forEachSurface(action: (ReloadableUiSurface) -> Unit) {
		for (ref in surfaces) {
			val surface = ref.get()
			if (surface == null) {
				surfaces.remove(ref)
			} else {
				// One broken surface must never stop the others (or the game loop).
				runCatching { action(surface) }
			}
		}
	}
}
