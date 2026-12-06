package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.ScrollableColumn
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.input.FocusManager
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.fillMaxWidth
import dev.pandasystems.pandalib.ui.modifier.size
import kotlin.test.Test
import kotlin.test.assertEquals

class ScrollableColumnTest {
	@Test
	fun `scrolling alone moves the content without any other recomposition`() {
		val dispatcher = InputDispatcher(FocusManager())
		val host = CompositionHost {
			Column(modifier = Modifier.size(200, 60)) {
				ScrollableColumn(modifier = Modifier.fillMaxWidth()) {
					repeat(10) { Spacer(Modifier.size(80, 20)) }
				}
			}
		}
		host.layout(200, 200)
		dispatcher.dispatchMouseScrolled(host.rootNode, 10.0, 10.0, 0.0, -1.0)
		host.layout(200, 200)
		val scrollNode = host.rootNode.children.single().children.single()
		assertEquals(-18, scrollNode.children[0].y)
	}
}
