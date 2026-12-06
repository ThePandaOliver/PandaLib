package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.animation.LinearEasing
import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.animation.animateColorAsState
import dev.pandasystems.pandalib.ui.animation.animateFloatAsState
import dev.pandasystems.pandalib.ui.animation.animateIntAsState
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import kotlin.test.Test
import kotlin.test.assertEquals

class AnimationsTest {
	@Test
	fun `animateFloatAsState, animateIntAsState, and animateColorAsState interpolate over UiFrameClock`() {
		var baseTime = 10_000_000_000L
		UiFrameClock.advanceFrame(baseTime)

		val expanded = mutableStateOf(false)
		var observedFloat = -1f
		var observedInt = -1
		var observedColor = 0

		val host = CompositionHost {
			val animFloat = animateFloatAsState(
				targetValue = if (expanded.value) 100f else 0f,
				durationMillis = 100L,
				easing = LinearEasing
			)
			val animInt = animateIntAsState(
				targetValue = if (expanded.value) 200 else 0,
				durationMillis = 100L,
				easing = LinearEasing
			)
			val animColor = animateColorAsState(
				targetColor = if (expanded.value) 0xFF64C832.toInt() else 0x00000000,
				durationMillis = 100L,
				easing = LinearEasing
			)
			observedFloat = animFloat.value
			observedInt = animInt.value
			observedColor = animColor.value
			Spacer(Modifier.size(animInt.value, 10))
		}

		host.layout(300, 100)
		assertEquals(0f, observedFloat)
		assertEquals(0, observedInt)
		assertEquals(0x00000000, observedColor)

		// Trigger target change
		expanded.value = true
		host.layout(300, 100)
		assertEquals(0f, observedFloat)

		// Halfway (50 ms)
		baseTime += 50_000_000L
		UiFrameClock.advanceFrame(baseTime)
		host.layout(300, 100)
		assertEquals(50f, observedFloat, 0.01f)
		assertEquals(100, observedInt)
		// A: 128 (0x80), R: 50 (0x32), G: 100 (0x64), B: 25 (0x19)
		assertEquals(0x80326419.toInt(), observedColor)

		// Complete (100 ms)
		baseTime += 50_000_000L
		UiFrameClock.advanceFrame(baseTime)
		host.layout(300, 100)
		assertEquals(100f, observedFloat, 0.01f)
		assertEquals(200, observedInt)
		assertEquals(0xFF64C832.toInt(), observedColor)

		host.dispose()
	}
}
