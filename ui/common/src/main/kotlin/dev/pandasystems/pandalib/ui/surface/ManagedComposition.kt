package dev.pandasystems.pandalib.ui.surface

import dev.pandasystems.pandalib.ui.dev.DevComposition
import dev.pandasystems.pandalib.ui.dev.DevErrorCard
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.RememberSnapshot
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.HotReloadStatus
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import kotlin.coroutines.CoroutineContext

/**
 * Owns the [CompositionHost] of a surface and implements the reload behaviour once for all surfaces.
 *
 * When dev tools are off this is a plain lazily-created host: content is not wrapped and nothing is caught.
 * When they are on, errors in UI code are caught and shown as an error card instead of crashing the game.
 */
internal class ManagedComposition(
	private val coroutineContext: CoroutineContext,
	private val guarded: Boolean,
	private val content: UiScope.() -> Unit
) : DevComposition {
	constructor(coroutineContext: CoroutineContext, content: UiScope.() -> Unit) :
		this(coroutineContext, HotReloadUi.isEnabled, content)

	private var host: CompositionHost? = null
	private var saved: RememberSnapshot? = null

	/** The live host, or null if none has been created yet. */
	override val current: CompositionHost? get() = host

	/** Set when guarded content has thrown, since the error card hides that from the caller. */
	private var contentFailed = false

	private val guardedContent: UiScope.() -> Unit = if (guarded) {
		{
			try {
				content()
			} catch (t: Throwable) {
				contentFailed = true
				HotReloadStatus.reportError(t)
				DevErrorCard(t)
			}
		}
	} else {
		content
	}

	fun ensure(): CompositionHost {
		host?.let { return it }
		val created = CompositionHost(
			coroutineContext = coroutineContext,
			restoredState = saved.also { saved = null },
			content = guardedContent
		)
		host = created
		return created
	}

	/** Lays out at the given size. In dev mode a failure restarts the composition instead of propagating. */
	override fun layout(width: Int, height: Int): CompositionHost {
		if (!guarded) return ensure().also { it.layout(width, height) }
		return try {
			ensure().also { it.layout(width, height) }
		} catch (t: Throwable) {
			HotReloadStatus.reportError(t)
			restart(keepState = false)
			ensure().also { it.layout(width, height) }
		}
	}

	fun refresh() {
		val h = host ?: return
		try {
			h.invalidateAll()
			h.recomposeIfNeeded()
		} catch (t: Throwable) {
			HotReloadStatus.reportError(t)
			restart(keepState = true)
		}
	}

	/** Dispose and rebuild. Falls back from keeping state, to a clean start, to leaving the error card. */
	override fun restart(keepState: Boolean) {
		val old = host
		saved = if (keepState) {
			runCatching { old?.captureRememberedState(HotReloadUi::isTransferable) }.getOrNull()
		} else {
			null
		}
		runCatching { old?.dispose() }
		host = null
		try {
			contentFailed = false
			ensure()
			if (keepState && contentFailed) {
				// The carried over values may be what no longer fits the new code, so try once without them.
				HotReloadStatus.clearError()
				runCatching { host?.dispose() }
				host = null
				ensure()
			}
		} catch (t: Throwable) {
			HotReloadStatus.reportError(t)
			saved = null
			host = null
			if (keepState) runCatching { ensure() }
		}
	}

	override fun dispose() {
		runCatching { host?.dispose() }
		host = null
		saved = null
	}
}
