package dev.pandasystems.pandalib.ui.animation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import dev.pandasystems.pandalib.ui.dsl.UiScope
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

@Composable
fun UiScope.animateFloatAsState(
	targetValue: Float,
	durationMillis: Long = 200L,
	easing: Easing = EaseOutCubic
): State<Float> = animateAsState(targetValue, durationMillis, easing) { a, b, t -> a + (b - a) * t }

@Composable
fun UiScope.animateIntAsState(
	targetValue: Int,
	durationMillis: Long = 200L,
	easing: Easing = EaseOutCubic
): State<Int> = animateAsState(targetValue, durationMillis, easing) { a, b, t -> (a + (b - a) * t).roundToInt() }

@Composable
fun UiScope.animateColorAsState(
	targetColor: Int,
	durationMillis: Long = 200L,
	easing: Easing = EaseOutCubic
): State<Int> = animateAsState(targetColor, durationMillis, easing, ::lerpArgb)

/** Moves a value towards [target] on the composition's frame clock, starting from wherever it is. */
@Composable
private fun <T> animateAsState(
	target: T,
	durationMillis: Long,
	easing: Easing,
	lerp: (T, T, Float) -> T
): State<T> {
	val state = remember { mutableStateOf(target) }
	val currentDuration = rememberUpdatedState(durationMillis)
	val currentEasing = rememberUpdatedState(easing)
	LaunchedEffect(target) {
		val start = state.value
		if (start == target) return@LaunchedEffect
		var startTime = -1L
		var progress = 0f
		while (progress < 1f && currentDuration.value > 0L) {
			withFrameNanos { now ->
				if (startTime < 0L) startTime = now
				progress = ((now - startTime) / 1_000_000f / currentDuration.value).coerceIn(0f, 1f)
				if (progress < 1f) state.value = lerp(start, target, currentEasing.value.transform(progress))
			}
		}
		state.value = target
	}
	return state
}

private fun lerpArgb(a: Int, b: Int, t: Float): Int {
	fun channel(shift: Int): Int {
		val from = (a ushr shift) and 0xFF
		val to = (b ushr shift) and 0xFF
		return (from + (to - from) * t).roundToInt().coerceIn(0, 255) shl shift
	}
	return channel(24) or channel(16) or channel(8) or channel(0)
}
