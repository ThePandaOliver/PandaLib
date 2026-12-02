package dev.pandasystems.pandalib.ui.hotreload

/**
 * Whether a hot reload is currently in progress. Read by the dev indicator; written by the engine.
 */
object HotReloadStatus {
	private const val MIN_BUSY_NANOS = 700_000_000L

	@Volatile
	private var compiling = false

	@Volatile
	private var failed = false

	@Volatile
	private var busyUntilNanos = 0L

	/** True from the moment a change is detected until it has been applied (and a short minimum after). */
	val isBusy: Boolean
		get() = compiling || System.nanoTime() < busyUntilNanos

	/** True if the last reload failed to compile or load. Cleared when the next reload starts. */
	val hasError: Boolean
		get() = failed

	internal fun begin() {
		compiling = true
		failed = false
	}

	internal fun finish(error: Boolean) {
		compiling = false
		failed = error
		busyUntilNanos = System.nanoTime() + MIN_BUSY_NANOS
	}
}
