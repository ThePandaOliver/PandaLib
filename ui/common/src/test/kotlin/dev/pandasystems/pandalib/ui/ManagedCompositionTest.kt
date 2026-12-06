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
}
