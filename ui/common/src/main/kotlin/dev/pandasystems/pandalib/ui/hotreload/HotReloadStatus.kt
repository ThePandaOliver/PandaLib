package dev.pandasystems.pandalib.ui.hotreload

/**
 * Whether a hot reload is in progress and whether the UI last failed. Read by the dev indicator.
 */
object HotReloadStatus {
	private const val MIN_BUSY_NANOS = 250_000_000L

	@Volatile
	private var reloading = false

	@Volatile
	private var busyUntilNanos = 0L

	/** The last error thrown by UI code while dev tools were on, or null if the UI is healthy. */
	@Volatile
	var lastError: Throwable? = null
		private set

	/** True from the moment a class change is detected until it has been applied (and a short minimum after). */
	val isBusy: Boolean
		get() = reloading || System.nanoTime() < busyUntilNanos

	val hasError: Boolean
		get() = lastError != null

	internal fun begin() {
		reloading = true
	}

	internal fun finish() {
		reloading = false
		busyUntilNanos = System.nanoTime() + MIN_BUSY_NANOS
	}

	internal fun reportError(error: Throwable) {
		lastError = error
	}

	internal fun clearError() {
		lastError = null
	}
}
