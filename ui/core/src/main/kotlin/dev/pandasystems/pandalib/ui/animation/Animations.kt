package dev.pandasystems.pandalib.ui.animation

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.state.RememberObserver
import dev.pandasystems.pandalib.ui.state.State
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.pow
import kotlin.math.roundToInt

fun interface Easing {
	fun transform(fraction: Float): Float
}

val LinearEasing = Easing { it }
val EaseOutCubic = Easing { t -> 1f - (1f - t).pow(3) }
val EaseInOutCubic = Easing { t ->
	if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
}

object UiFrameClock {
	private val listeners = CopyOnWriteArrayList<(Long) -> Unit>()

	var currentTimeNanos: Long = System.nanoTime()
		private set

	fun advanceFrame(timeNanos: Long = System.nanoTime()) {
		currentTimeNanos = timeNanos
		for (listener in listeners) {
			listener(timeNanos)
		}
	}

	internal fun addFrameListener(listener: (Long) -> Unit): () -> Unit {
		listeners.add(listener)
		return { listeners.remove(listener) }
	}
}

fun UiScope.animateFloatAsState(
	targetValue: Float,
	durationMillis: Long = 200L,
	easing: Easing = EaseOutCubic
): State<Float> {
	val anim = remember { FloatAnimationState(targetValue, durationMillis, easing) }
	anim.updateTarget(targetValue, durationMillis, easing)
	return anim.state
}

fun UiScope.animateIntAsState(
	targetValue: Int,
	durationMillis: Long = 200L,
	easing: Easing = EaseOutCubic
): State<Int> {
	val anim = remember { IntAnimationState(targetValue, durationMillis, easing) }
	anim.updateTarget(targetValue, durationMillis, easing)
	return anim.state
}

fun UiScope.animateColorAsState(
	targetColor: Int,
	durationMillis: Long = 200L,
	easing: Easing = EaseOutCubic
): State<Int> {
	val anim = remember { ColorAnimationState(targetColor, durationMillis, easing) }
	anim.updateTarget(targetColor, durationMillis, easing)
	return anim.state
}

private class FloatAnimationState(
	initialValue: Float,
	private var durationMillis: Long,
	private var easing: Easing
) : RememberObserver {
	val state = mutableStateOf(initialValue)
	private var startValue = initialValue
	private var targetValue = initialValue
	private var startTimeNanos = UiFrameClock.currentTimeNanos
	private var active = false
	private var removeListener: (() -> Unit)? = null

	fun updateTarget(newTarget: Float, durationMillis: Long, easing: Easing) {
		this.durationMillis = durationMillis
		this.easing = easing
		if (newTarget == targetValue) return
		startValue = state.value
		targetValue = newTarget
		if (durationMillis <= 0L) {
			state.value = newTarget
			active = false
		} else {
			startTimeNanos = UiFrameClock.currentTimeNanos
			active = true
		}
	}

	override fun onRemembered() {
		removeListener = UiFrameClock.addFrameListener { nowNanos ->
			if (!active) return@addFrameListener
			val elapsedMs = (nowNanos - startTimeNanos) / 1_000_000f
			val raw = (elapsedMs / durationMillis.toFloat()).coerceIn(0f, 1f)
			val eased = easing.transform(raw)
			state.value = startValue + (targetValue - startValue) * eased
			if (raw >= 1f) {
				state.value = targetValue
				active = false
			}
		}
	}

	override fun onForgotten() {
		removeListener?.invoke()
		removeListener = null
		active = false
	}

	override fun onAbandoned() = Unit
}

private class IntAnimationState(
	initialValue: Int,
	private var durationMillis: Long,
	private var easing: Easing
) : RememberObserver {
	val state = mutableStateOf(initialValue)
	private var startValue = initialValue
	private var targetValue = initialValue
	private var startTimeNanos = UiFrameClock.currentTimeNanos
	private var active = false
	private var removeListener: (() -> Unit)? = null

	fun updateTarget(newTarget: Int, durationMillis: Long, easing: Easing) {
		this.durationMillis = durationMillis
		this.easing = easing
		if (newTarget == targetValue) return
		startValue = state.value
		targetValue = newTarget
		if (durationMillis <= 0L) {
			state.value = newTarget
			active = false
		} else {
			startTimeNanos = UiFrameClock.currentTimeNanos
			active = true
		}
	}

	override fun onRemembered() {
		removeListener = UiFrameClock.addFrameListener { nowNanos ->
			if (!active) return@addFrameListener
			val elapsedMs = (nowNanos - startTimeNanos) / 1_000_000f
			val raw = (elapsedMs / durationMillis.toFloat()).coerceIn(0f, 1f)
			val eased = easing.transform(raw)
			state.value = (startValue + (targetValue - startValue) * eased).roundToInt()
			if (raw >= 1f) {
				state.value = targetValue
				active = false
			}
		}
	}

	override fun onForgotten() {
		removeListener?.invoke()
		removeListener = null
		active = false
	}

	override fun onAbandoned() = Unit
}

private class ColorAnimationState(
	initialColor: Int,
	private var durationMillis: Long,
	private var easing: Easing
) : RememberObserver {
	val state = mutableStateOf(initialColor)
	private var startColor = initialColor
	private var targetColor = initialColor
	private var startTimeNanos = UiFrameClock.currentTimeNanos
	private var active = false
	private var removeListener: (() -> Unit)? = null

	fun updateTarget(newTarget: Int, durationMillis: Long, easing: Easing) {
		this.durationMillis = durationMillis
		this.easing = easing
		if (newTarget == targetColor) return
		startColor = state.value
		targetColor = newTarget
		if (durationMillis <= 0L) {
			state.value = newTarget
			active = false
		} else {
			startTimeNanos = UiFrameClock.currentTimeNanos
			active = true
		}
	}

	override fun onRemembered() {
		removeListener = UiFrameClock.addFrameListener { nowNanos ->
			if (!active) return@addFrameListener
			val elapsedMs = (nowNanos - startTimeNanos) / 1_000_000f
			val raw = (elapsedMs / durationMillis.toFloat()).coerceIn(0f, 1f)
			val eased = easing.transform(raw)
			state.value = lerpArgb(startColor, targetColor, eased)
			if (raw >= 1f) {
				state.value = targetColor
				active = false
			}
		}
	}

	override fun onForgotten() {
		removeListener?.invoke()
		removeListener = null
		active = false
	}

	override fun onAbandoned() = Unit

	private fun lerpArgb(a: Int, b: Int, t: Float): Int {
		val aA = (a ushr 24) and 0xFF
		val aR = (a ushr 16) and 0xFF
		val aG = (a ushr 8) and 0xFF
		val aB = a and 0xFF

		val bA = (b ushr 24) and 0xFF
		val bR = (b ushr 16) and 0xFF
		val bG = (b ushr 8) and 0xFF
		val bB = b and 0xFF

		val rA = (aA + (bA - aA) * t).roundToInt().coerceIn(0, 255)
		val rR = (aR + (bR - aR) * t).roundToInt().coerceIn(0, 255)
		val rG = (aG + (bG - aG) * t).roundToInt().coerceIn(0, 255)
		val rB = (aB + (bB - aB) * t).roundToInt().coerceIn(0, 255)
		return (rA shl 24) or (rR shl 16) or (rG shl 8) or rB
	}
}
