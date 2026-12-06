package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.interactive.Button
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dev.SourceTrace
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.node.UiNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DevToolsTest {
	@Test
	fun `a component redrawing itself keeps pointing at the code that used it`() {
		SourceTrace.capturing = true
		try {
			val host = CompositionHost { Button(onClick = {}) { Box(Modifier.size(40, 10)) {} } }
			host.layout(200, 100)
			fun nodes(node: UiNode): List<UiNode> = node.children.flatMap { listOf(it) + nodes(it) }
			fun files() = nodes(host.rootNode).map { it.debugSource?.primary?.file }
			val before = files()
			assertTrue(before.isNotEmpty() && before.all { it == "DevToolsTest.kt" }, "before: $before")

			// Hovering changes state inside Button, so only library code runs when it recomposes.
			InputDispatcher().updateHover(host.rootNode, 5.0, 5.0)
			assertTrue(host.recomposeIfNeeded(), "hover did not recompose")
			assertEquals(before, files())
			host.dispose()
		} finally {
			SourceTrace.capturing = false
		}
	}

	@Test
	fun `source locations are only captured while enabled and point at the calling file`() {
		var captured: Any? = null
		val host = CompositionHost { Column { } }
		assertNull(host.rootNode.children.single().debugSource)

		SourceTrace.capturing = true
		try {
			val tracked = CompositionHost { Column { } }
			captured = tracked.rootNode.children.single().debugSource
			tracked.dispose()
		} finally {
			SourceTrace.capturing = false
		}

		val frame = assertNotNull(captured as? SourceTrace).primary
		assertEquals("DevToolsTest.kt", frame?.file)
		host.dispose()
	}
}
