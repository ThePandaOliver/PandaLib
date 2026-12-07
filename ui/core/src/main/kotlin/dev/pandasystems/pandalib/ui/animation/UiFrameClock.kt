package dev.pandasystems.pandalib.ui.animation

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.MonotonicFrameClock

/**
 * The frame clock of one composition. Whoever draws the UI calls [sendFrame] once a frame with real time; what
 * animations see is that time scaled by [UiTimeControls].
 */
class UiFrameClock : MonotonicFrameClock {
	private val broadcast = BroadcastFrameClock()
	private var lastRealNanos: Long? = null
	private var seenStep = UiTimeControls.stepCount

	/** The time of the last frame, as animations see it. */
	var frameTimeNanos: Long = 0L
		private set

	override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = broadcast.withFrameNanos(onFrame)

	/** Whether this frame may advance animations: not while paused, except for the one frame of a step. */
	internal fun advance(realNanos: Long): Boolean {
		val last = lastRealNanos
		lastRealNanos = realNanos
		val steps = UiTimeControls.stepCount - seenStep
		seenStep = UiTimeControls.stepCount
		frameTimeNanos = when {
			last == null -> realNanos
			UiTimeControls.paused -> frameTimeNanos + steps * UiTimeControls.STEP_NANOS
			else -> frameTimeNanos + ((realNanos - last).coerceAtLeast(0L) * UiTimeControls.speed.toDouble()).toLong()
		}
		return !UiTimeControls.paused || steps > 0
	}

	internal fun sendFrame() = broadcast.sendFrame(frameTimeNanos)
}

/**
 * Pause, single step and slow motion for animations in every composition. Recomposition keeps running while paused.
 * Meant for development tools.
 */
object UiTimeControls {
	const val STEP_NANOS: Long = 16_666_667L

	@Volatile
	var paused: Boolean = false

	@Volatile
	var speed: Float = 1f

	@Volatile
	internal var stepCount: Int = 0
		private set

	/** While [paused], advances animations by one frame. */
	fun step() {
		stepCount++
	}
}
