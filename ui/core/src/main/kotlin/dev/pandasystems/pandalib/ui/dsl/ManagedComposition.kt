package dev.pandasystems.pandalib.ui.dsl

import dev.pandasystems.pandalib.ui.dev.DevErrorCard
import kotlin.coroutines.CoroutineContext

/**
 * Owns the [CompositionHost] of a surface: created lazily, laid out at a size, and rebuilt on request.
 *
 * Unguarded, content is not wrapped and errors propagate. Guarded (the preview), errors in UI code are caught and
 * shown as an error card instead, and a restart that keeps state tries once more without it if the carried over
 * values are what no longer fit.
 */
class ManagedComposition(
	private val coroutineContext: CoroutineContext,
	private val guarded: Boolean,
	/** Whether a `remember`ed value may be carried into the rebuilt composition on a restart that keeps state. */
	private val isTransferable: (Any?) -> Boolean,
	private val content: UiScope.() -> Unit
) {
	constructor(coroutineContext: CoroutineContext, content: UiScope.() -> Unit) :
		this(coroutineContext, false, { true }, content)

	private var host: CompositionHost? = null
	private var saved: RememberSnapshot? = null

	/** The live host, or null if none has been created yet. */
	val current: CompositionHost? get() = host

	/** Set when guarded content has thrown, since the error card hides that from the caller. */
	private var contentFailed = false

	private val guardedContent: UiScope.() -> Unit = if (guarded) {
		{
			try {
				content()
			} catch (t: Throwable) {
				contentFailed = true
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
	fun layout(width: Int, height: Int): CompositionHost {
		if (!guarded) return ensure().also { it.layout(width, height) }
		return try {
			ensure().also { it.layout(width, height) }
		} catch (t: Throwable) {
			restart(keepState = false)
			ensure().also { it.layout(width, height) }
		}
	}

	/** Dispose and rebuild. Falls back from keeping state, to a clean start, to leaving the error card. */
	fun restart(keepState: Boolean) {
		val old = host
		saved = if (keepState) {
			runCatching { old?.captureRememberedState(isTransferable) }.getOrNull()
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
				runCatching { host?.dispose() }
				host = null
				ensure()
			}
		} catch (t: Throwable) {
			saved = null
			host = null
			if (keepState) runCatching { ensure() }
		}
	}

	fun dispose() {
		runCatching { host?.dispose() }
		host = null
		saved = null
	}
}
