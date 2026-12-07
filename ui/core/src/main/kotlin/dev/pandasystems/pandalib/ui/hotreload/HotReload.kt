package dev.pandasystems.pandalib.ui.hotreload

import java.util.Queue
import java.util.concurrent.CopyOnWriteArrayList

/**
 * How long the agent took over one reload.
 *
 * @property files the changed class files it looked at, including those it skipped
 * @property detectMillis from the first changed file until the classes were redefined, including the wait for the build
 * to finish writing
 */
data class ReloadTimings(val files: Int, val detectMillis: Long, val redefineMillis: Long, val reinitMillis: Long) {
	/** Everything from the first changed file to the new UI. */
	fun totalMillis(recomposeMillis: Long?): Long = detectMillis + redefineMillis + reinitMillis + (recomposeMillis ?: 0)

	/** The line logged for each reload. [recomposeMillis] is null when no UI was open to create again. */
	fun describe(reloaded: Int, recomposeMillis: Long?): String =
		"Hot reload: $reloaded/$files classes, detect $detectMillis ms, redefine $redefineMillis ms, " +
			"reinit $reinitMillis ms, recompose " + (recomposeMillis?.let { "$it ms" } ?: "- (no UI shown)")
}

/** What the hot reload agent reported. */
sealed interface HotReloadEvent {
	/** Classes were redefined. [restartReasons] lists changes that only take full effect after a restart. */
	data class Classes(
		val reloaded: List<String>,
		val restartReasons: List<String>,
		val timings: ReloadTimings? = null
	) : HotReloadEvent

	/** Files in a watched resource directory changed. */
	data object Resources : HotReloadEvent
}

/**
 * Hot reload in a development client. It is inactive, and costs nothing, unless the game was started with it
 * (the `runClientHotReload` Gradle task).
 *
 * After code is reloaded every composition is disposed and created again. State held outside compositions survives;
 * `remember`ed state does not. Registries are filled once at startup, so changes to them always need a restart.
 */
object HotReload {
	/** The system property that turns hot reload on. */
	const val PROPERTY: String = "pandalib.hotreload"

	/** The system property under which the agent puts its queue of messages. */
	private const val EVENTS = "pandalib.hotreload.events"

	val isActive: Boolean get() = activeOverride ?: active

	private val active = java.lang.Boolean.getBoolean(PROPERTY)

	/** For tests. */
	internal var activeOverride: Boolean? = null

	/** Counts reloads. A composition made in an earlier generation is stale. */
	@Volatile
	var generation: Int = 0
		private set

	/** The names of the classes the latest reload replaced. */
	var lastReloaded: List<String> = emptyList()
		private set

	private var recompositionNanos: Long? = null

	/** For compositions: time spent creating one again after a reload. Render thread. */
	internal fun recordRecomposition(nanos: Long) {
		recompositionNanos = (recompositionNanos ?: 0) + nanos
	}

	/**
	 * For platforms: the time spent creating compositions again since the last call, or null if none was. Surfaces create
	 * theirs when next drawn, so ask after a frame. Render thread.
	 */
	fun takeRecompositionNanos(): Long? = recompositionNanos.also { recompositionNanos = null }

	/** The platform's description of the latest reload and its timings, for development tools. */
	var lastReport: String? = null

	private val listeners = CopyOnWriteArrayList<() -> Unit>()

	/**
	 * Runs [listener] on the render thread after each reload of classes, to repeat setup that is safe to repeat, such
	 * as reading config or clearing caches. Does nothing when hot reload is inactive. Close the result to unregister.
	 */
	fun onReload(listener: () -> Unit): AutoCloseable {
		if (!isActive) return AutoCloseable {}
		listeners.add(listener)
		return AutoCloseable { listeners.remove(listener) }
	}

	/** For platforms: takes the messages the agent has sent since the last call. */
	fun poll(): List<HotReloadEvent> {
		if (!isActive) return emptyList()
		@Suppress("UNCHECKED_CAST")
		val queue = System.getProperties()[EVENTS] as? Queue<String> ?: return emptyList()
		return generateSequence { queue.poll() }.mapNotNull(::parse).toList()
	}

	/** For platforms: creates compositions again, for changes that are not code, such as new translations. */
	fun recreateCompositions() {
		generation++
	}

	/** For platforms: call on the render thread after classes were redefined. */
	fun reload(classes: List<String> = emptyList()) {
		recompositionNanos = null
		lastReloaded = classes
		generation++
		for (listener in listeners) {
			try {
				listener()
			} catch (e: Throwable) {
				if (e.isFatal()) throw e
				System.err.println("[PandaLib hot reload] A reload listener failed")
				e.printStackTrace()
			}
		}
	}

	internal fun parse(message: String): HotReloadEvent? {
		val lines = message.split('\n')
		return when (lines.first()) {
			"classes" -> {
				val rest = lines.drop(2)
				val timings = rest.firstOrNull()?.let(::parseTimings)
				HotReloadEvent.Classes(
					reloaded = lines.getOrElse(1) { "" }.split(' ').filter { it.isNotEmpty() },
					restartReasons = rest.drop(if (timings != null) 1 else 0).filter { it.isNotEmpty() },
					timings = timings
				)
			}

			"resources" -> HotReloadEvent.Resources
			else -> null
		}
	}

	private fun parseTimings(line: String): ReloadTimings? {
		val parts = line.split(' ')
		if (parts.size != 5 || parts[0] != "timings") return null
		val numbers = parts.drop(1).map { it.toLongOrNull() ?: return null }
		return ReloadTimings(numbers[0].toInt(), numbers[1], numbers[2], numbers[3])
	}
}

/** Errors the game cannot be expected to survive. A stack overflow in UI code unwinds fine, so it is not one. */
internal fun Throwable.isFatal(): Boolean = this is VirtualMachineError && this !is StackOverflowError
