package dev.pandasystems.pandalib.ui

import androidx.compose.runtime.mutableStateOf
import dev.pandasystems.pandalib.ui.animation.LinearEasing
import dev.pandasystems.pandalib.ui.animation.UiTimeControls
import dev.pandasystems.pandalib.ui.animation.animateColorAsState
import dev.pandasystems.pandalib.ui.animation.animateFloatAsState
import dev.pandasystems.pandalib.ui.animation.animateIntAsState
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MS = 1_000_000L

class AnimationsTest {
	@AfterTest
	fun resetTimeControls() {
		UiTimeControls.paused = false
		UiTimeControls.speed = 1f
	}

	@Test
	fun `animateFloatAsState, animateIntAsState, and animateColorAsState interpolate over the frame clock`() {
		val expanded = mutableStateOf(false)
		var observedFloat = -1f
		var observedInt = -1
		var observedColor = 0

		val host = CompositionHost {
			val animFloat = animateFloatAsState(if (expanded.value) 100f else 0f, 100L, LinearEasing)
			val animInt = animateIntAsState(if (expanded.value) 200 else 0, 100L, LinearEasing)
			val animColor = animateColorAsState(if (expanded.value) 0xFF64C832.toInt() else 0x00000000, 100L, LinearEasing)
			observedFloat = animFloat.value
			observedInt = animInt.value
			observedColor = animColor.value
			Spacer(Modifier.size(animInt.value, 10))
		}
		var now = 10_000 * MS
		fun frame(advanceMillis: Long) {
			now += advanceMillis * MS
			host.frame(now)
			// A second frame at the same time shows what the first one wrote.
			host.frame(now)
		}

		frame(0)
		assertEquals(0f, observedFloat)

		expanded.value = true
		frame(0) // starts the animations
		frame(0) // their first frame
		assertEquals(0f, observedFloat)

		frame(50)
		assertEquals(50f, observedFloat, 0.01f)
		assertEquals(100, observedInt)
		// A: 128 (0x80), R: 50 (0x32), G: 100 (0x64), B: 25 (0x19)
		assertEquals(0x80326419.toInt(), observedColor)

		frame(50)
		assertEquals(100f, observedFloat, 0.01f)
		assertEquals(200, observedInt)
		assertEquals(0xFF64C832.toInt(), observedColor)

		host.dispose()
	}

	@Test
	fun `pausing, stepping and slow motion control animation time`() {
		val target = mutableStateOf(0f)
		var observed = -1f
		val host = CompositionHost {
			observed = animateFloatAsState(target.value, 1000L, LinearEasing).value
		}
		var now = 10_000 * MS
		fun frame(advanceMillis: Long) {
			now += advanceMillis * MS
			host.frame(now)
			host.frame(now)
		}
		frame(0)
		target.value = 1000f
		frame(0)
		frame(0)
		frame(100)
		assertEquals(100f, observed, 0.5f)

		UiTimeControls.paused = true
		frame(500)
		assertEquals(100f, observed, 0.5f)

		// Recomposition keeps working while animations are paused.
		UiTimeControls.step()
		frame(500)
		assertEquals(116.7f, observed, 0.5f)

		UiTimeControls.paused = false
		UiTimeControls.speed = 0.5f
		frame(100)
		assertEquals(166.7f, observed, 0.5f)
		host.dispose()
	}
}
