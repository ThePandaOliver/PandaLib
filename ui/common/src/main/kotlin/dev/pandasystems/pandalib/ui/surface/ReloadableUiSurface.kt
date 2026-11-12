package dev.pandasystems.pandalib.ui.surface

import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

interface ReloadableUiSurface {
	fun reloadComposition()
}

object UiReloadRegistry {
	private val surfaces = CopyOnWriteArrayList<WeakReference<ReloadableUiSurface>>()
	private val activeSurface = ThreadLocal<ReloadableUiSurface?>()

	fun register(surface: ReloadableUiSurface) {
		surfaces.removeIf { it.get() == null }
		surfaces.add(WeakReference(surface))
	}

	fun currentComposingSurface(): ReloadableUiSurface? = activeSurface.get()

	fun <T> withComposingSurface(surface: ReloadableUiSurface, block: () -> T): T {
		val previous = activeSurface.get()
		activeSurface.set(surface)
		return try {
			block()
		} finally {
			activeSurface.set(previous)
		}
	}

	fun reloadAll() {
		for (ref in surfaces) {
			val surface = ref.get()
			if (surface == null) {
				surfaces.remove(ref)
			} else {
				surface.reloadComposition()
			}
		}
	}
}
