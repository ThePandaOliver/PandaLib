package dev.pandasystems.pandalib.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.ManagedComposition
import dev.pandasystems.pandalib.ui.hotreload.HotReload
import dev.pandasystems.pandalib.ui.hotreload.HotReloadEvent
import dev.pandasystems.pandalib.ui.hotreload.ReloadTimings
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class HotReloadTest {
	@BeforeTest
	fun activate() {
		HotReload.activeOverride = true
	}

	@AfterTest
	fun restore() {
		HotReload.activeOverride = null
	}

	@Test
	fun `a reload recreates the composition from the same content`() {
		var created = 0
		var disposed = 0
		var discarded = 0
		val composition = ManagedComposition({
			remember { created++ }
			DisposableEffect(Unit) { onDispose { disposed++ } }
			Spacer(Modifier.size(1, 1))
		}) { discarded++ }

		val first = composition.layout(10, 10)
		assertSame(first, composition.layout(10, 10))

		HotReload.reload()
		val second = composition.layout(10, 10)

		assertNotNull(second)
		assertNotSame(first, second)
		assertEquals(listOf(2, 1, 1), listOf(created, disposed, discarded))
		composition.dispose()
	}

	@Test
	fun `input after a reload does not reach the outdated composition`() {
		val composition = ManagedComposition({ })
		composition.layout(10, 10)
		HotReload.reload()
		assertNull(composition.ifPresent { it })
	}

	@Test
	fun `failing UI code is contained until the next reload`() {
		var broken = true
		var attempts = 0
		val composition = ManagedComposition({
			attempts++
			if (broken) error("broken")
		})

		assertNull(composition.layout(10, 10))
		assertNull(composition.layout(10, 10))
		assertEquals("broken", composition.error?.message)
		assertEquals(1, attempts)

		broken = false
		HotReload.reload()

		assertNotNull(composition.layout(10, 10))
		assertNull(composition.error)
		composition.dispose()
	}

	@Test
	fun `a stack overflow and a failing callback are contained too`() {
		val composition = ManagedComposition({ })
		composition.layout(10, 10)
		composition.ifPresent<Unit> { throw StackOverflowError() }
		assertNotNull(composition.error)
		assertNull(composition.current)
	}

	@Test
	fun `errors are thrown as usual without hot reload`() {
		HotReload.activeOverride = false
		val composition = ManagedComposition({ error("broken") })
		assertFails { composition.layout(10, 10) }
		assertNull(composition.error)
	}

	@Test
	fun `listeners run on each reload until closed, and one failing does not stop the rest`() {
		var calls = 0
		val failing = HotReload.onReload { error("listener") }
		val counting = HotReload.onReload { calls++ }
		HotReload.reload()
		counting.close()
		failing.close()
		HotReload.reload()
		assertEquals(1, calls)
	}

	@Test
	fun `agent messages are parsed`() {
		assertEquals(
			HotReloadEvent.Classes(listOf("a.B", "a.C"), listOf("static initializer of B changed")),
			HotReload.parse("classes\na.B a.C\nstatic initializer of B changed")
		)
		assertEquals(HotReloadEvent.Classes(emptyList(), listOf("new Mixin M")), HotReload.parse("classes\n\nnew Mixin M"))
		assertEquals(HotReloadEvent.Resources, HotReload.parse("resources"))
		assertNull(HotReload.parse("something else"))
	}

	@Test
	fun `agent timings are parsed and described`() {
		val timings = ReloadTimings(files = 41, detectMillis = 120, redefineMillis = 85, reinitMillis = 2)
		assertEquals(
			HotReloadEvent.Classes(listOf("a.B"), listOf("new Mixin M"), timings),
			HotReload.parse("classes\na.B\ntimings 41 120 85 2\nnew Mixin M")
		)
		assertEquals(
			"Hot reload: 3/41 classes, detect 120 ms, redefine 85 ms, reinit 2 ms, recompose 18 ms",
			timings.describe(3, 18)
		)
		assertEquals(225, timings.totalMillis(18))
	}

	@Test
	fun `the time to create a composition again after a reload is recorded once`() {
		val composition = ManagedComposition({ })
		composition.layout(10, 10)
		HotReload.takeRecompositionNanos()

		HotReload.reload()
		assertNull(HotReload.takeRecompositionNanos(), "nothing has been drawn yet")
		composition.ifPresent { }
		composition.layout(10, 10)
		assertNotNull(HotReload.takeRecompositionNanos())

		composition.layout(10, 10)
		assertNull(HotReload.takeRecompositionNanos(), "an ordinary frame")
		composition.dispose()
	}
}
