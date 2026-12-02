package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.surface.ManagedComposition
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class ManagedCompositionTest {
	@Test
	fun `invalidateAll re-runs all content and keeps remembered state`() {
		var runs = 0
		var rootState: Any? = null
		var nestedState: Any? = null
		val host = CompositionHost {
			runs++
			rootState = remember { mutableStateOf(1) }
			Column {
				runs++
				nestedState = remember { mutableStateOf(2) }
			}
		}
		val root = rootState
		val nested = nestedState
		assertEquals(2, runs)

		host.invalidateAll()
		assertEquals(true, host.recomposeIfNeeded())

		assertEquals(4, runs)
		assertSame(root, rootState)
		assertSame(nested, nestedState)
		host.dispose()
	}

	@Test
	fun `refresh keeps the host and state`() {
		var state: Any? = null
		val composition = ManagedComposition(Dispatchers.Unconfined) { state = remember { mutableStateOf(0) } }
		val host = composition.ensure()
		val first = state

		composition.refresh()

		assertSame(host, composition.current)
		assertSame(first, state)
		composition.dispose()
	}

	@Test
	fun `restart keeping state carries remembered values over, a clean restart drops them`() {
		var state: Any? = null
		val composition = ManagedComposition(Dispatchers.Unconfined) { state = remember { mutableStateOf(0) } }
		composition.ensure()
		val first = state

		composition.restart(keepState = true)
		assertSame(first, state)

		composition.restart(keepState = false)
		assertNotSame(first, state)
		composition.dispose()
	}

	@Test
	fun `a failing refresh falls back to a restart instead of throwing`() {
		var broken = false
		var runs = 0
		val composition = ManagedComposition(Dispatchers.Unconfined) {
			runs++
			if (broken) error("broken edit")
		}
		composition.ensure()

		broken = true
		composition.refresh() // must not throw, even though every fallback fails too

		assertNull(composition.current)

		broken = false
		composition.restart(keepState = false)
		kotlin.test.assertNotNull(composition.current)
		composition.dispose()
	}
}
