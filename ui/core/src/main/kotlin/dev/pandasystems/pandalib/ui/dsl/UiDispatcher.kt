package dev.pandasystems.pandalib.ui.dsl

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext

/**
 * Queues coroutine work until the thread that draws the UI calls [flush], so recomposition and effects never run
 * anywhere else.
 */
internal class UiDispatcher : CoroutineDispatcher() {
	private val queue = ConcurrentLinkedQueue<Runnable>()

	override fun dispatch(context: CoroutineContext, block: Runnable) {
		queue.add(block)
	}

	/** Runs queued work, including work it queues. The limit keeps a `yield` loop from freezing the frame. */
	fun flush(limit: Int = 10_000) {
		repeat(limit) {
			(queue.poll() ?: return).run()
		}
	}
}
