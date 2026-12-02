package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class RememberAcrossReloadTest {
	private class Seen {
		var root: Any? = null
		var nested: Any? = null
		var dropped: Any? = null
		var keyed: Any? = null
	}

	private fun compose(seen: Seen, restored: dev.pandasystems.pandalib.ui.dsl.RememberSnapshot? = null) =
		CompositionHost(restoredState = restored) {
			seen.root = remember { mutableStateOf(1) }
			seen.dropped = remember { mutableStateOf(2) }
			Column {
				seen.nested = remember { mutableStateOf(3) }
				key("a") { seen.keyed = remember { mutableStateOf(4) } }
			}
		}

	@Test
	fun `remembered values survive rebuilding the composition`() {
		val first = Seen()
		val host1 = compose(first)
		val snapshot = host1.captureRememberedState { value ->
			// pretend the value of "dropped" belongs to a reloaded class
			value !== first.dropped
		}
		host1.dispose()

		val second = Seen()
		val host2 = compose(second, snapshot)

		assertSame(first.root, second.root)
		assertSame(first.nested, second.nested)
		assertSame(first.keyed, second.keyed)
		assertNotSame(first.dropped, second.dropped)
		host2.dispose()
	}
}
