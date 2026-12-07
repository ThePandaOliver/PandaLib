package dev.pandasystems.pandalib.ui.dsl

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.hotreload.HotReload
import dev.pandasystems.pandalib.ui.hotreload.isFatal

/**
 * Owns the [CompositionHost] of a surface: created lazily, and created again after a hot reload.
 *
 * With hot reload active, UI code that throws does not take the game down: the composition is discarded, [error] is
 * set for the surface to show, and the next reload tries again. Without it, errors are thrown as usual.
 *
 * @param inspectable see [CompositionHost]
 * @param onDiscard called whenever a host is thrown away, to forget anything that refers to its nodes
 */
class ManagedComposition(
	private val content: @Composable UiScope.() -> Unit,
	private val inspectable: Boolean = true,
	private val onDiscard: () -> Unit = {}
) {
	private var host: CompositionHost? = null
	private var generation = HotReload.generation

	/** Set while a composition thrown away by a reload has not been made again, with the time that has taken so far. */
	private var recreationNanos: Long? = null

	/** What stopped the UI, or null while it works. */
	var error: Throwable? = null
		private set

	/** The live host, or null if there is none. */
	val current: CompositionHost? get() = host

	/** Runs [block] on the host, creating it if needed. Null if the UI has failed. */
	fun <T> use(block: (CompositionHost) -> T): T? {
		discardIfStale()
		if (error != null) return null
		val before = recreationNanos
		recreationNanos = null
		val start = System.nanoTime()
		val result = guard { block(host ?: CompositionHost(inspectable = inspectable, content = content).also { host = it }) }
		// The first use after a reload: composing, laying out and, for surfaces that do it in the block, drawing
		if (before != null) HotReload.recordRecomposition(before + System.nanoTime() - start)
		return result
	}

	/** Runs [block] on the host if there is one. For input, which should not create a UI. */
	fun <T> ifPresent(block: (CompositionHost) -> T): T? {
		discardIfStale()
		val live = host ?: return null
		return guard { block(live) }
	}

	/** Runs [block], which calls into UI code, handling what it throws like the other functions do. */
	fun <T> guard(block: () -> T): T? {
		if (!HotReload.isActive) return block()
		return try {
			block()
		} catch (e: Throwable) {
			if (e.isFatal()) throw e
			fail(e)
			null
		}
	}

	/** Creates the host if needed, runs a frame and lays it out. */
	fun layout(width: Int, height: Int): CompositionHost? = use { it.also { host -> host.layout(width, height) } }

	fun dispose() {
		discard()
		error = null
		recreationNanos = null
	}

	private fun discardIfStale() {
		if (generation == HotReload.generation) return
		generation = HotReload.generation
		val shown = host != null || error != null
		val start = System.nanoTime()
		dispose()
		if (shown) recreationNanos = System.nanoTime() - start
	}

	private fun fail(failure: Throwable) {
		System.err.println("[PandaLib UI] UI code failed. It is created again after the next reload.")
		failure.printStackTrace()
		discard()
		error = failure
	}

	private fun discard() {
		val old = host ?: return
		host = null
		try {
			old.dispose()
			onDiscard()
		} catch (e: Throwable) {
			// Cleanup of a broken or outdated composition: report it, but there is nothing left to stop.
			if (!HotReload.isActive || e.isFatal()) throw e
			e.printStackTrace()
		}
	}
}
