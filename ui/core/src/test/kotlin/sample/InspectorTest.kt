// Its own package: the inspector tells user code from library code by package.
package sample

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.inspector.describe
import dev.pandasystems.pandalib.ui.inspector.packageHashOf
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.SizedDrawScope
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun lineHere(): Int = Throwable().stackTrace[1].lineNumber

private val lines = HashMap<String, Int>()

@Composable
private fun UiScope.Labelled(name: String, rows: Int) {
	Column(modifier = Modifier.padding(4).background(0xFF000000.toInt()).padding(horizontal = 1, vertical = 2)) {
		lines["title"] = lineHere() + 1
		Text(name)
		if (rows > 0) {
			lines["conditional"] = lineHere() + 1
			Text("conditional")
		}
		for (i in 0 until rows) {
			lines["row"] = lineHere() + 1
			Text("row $i")
		}
		lines["last"] = lineHere() + 1
		Text("last")
	}
}

@Composable
private fun UiScope.Later(shown: Boolean, label: String) {
	if (!shown) return
	lines["later"] = lineHere() + 1
	Column(
		modifier = Modifier.padding(1)
	) {
		Text(label)
	}
}

private class Recorder : InspectorHooks {
	val events = ArrayList<String>()
	var inserted = 0
	var removed = 0
	var updated = 0
	var measured = 0
	var layouts = 0

	override fun onNodeInserted(parent: UiNode, node: UiNode) {
		inserted++
	}

	override fun onNodeUpdated(node: UiNode) {
		updated++
	}

	override fun onNodeRemoved(parent: UiNode, node: UiNode) {
		removed++
	}

	override fun onNodeMeasured(node: UiNode) {
		measured++
	}

	override fun onLayoutPass(root: UiNode) {
		layouts++
	}
}

class InspectorTest {
	@AfterTest
	fun uninstall() {
		InspectorHooks.current = null
	}

	private fun UiNode.column() = children.single()

	@Test
	fun `nodes map back to the lines that called them`() {
		InspectorHooks.current = object : InspectorHooks {}
		val host = CompositionHost { Labelled("title", 2) }
		host.layout(100, 100)
		val inspection = assertNotNull(host.inspect())

		val texts = host.rootNode.column().children
		assertEquals(5, texts.size)
		val found = texts.map { inspection.userCall(it)!! }
		assertEquals(listOf("Text", "Text", "Text", "Text", "Text"), found.map { it.name })
		assertEquals(
			listOf("title", "conditional", "row", "row", "last").map { lines.getValue(it) },
			found.map { it.callSite!!.line }
		)
		assertEquals(setOf("InspectorTest.kt"), found.map { it.callSite!!.fileName }.toSet())
		assertEquals(packageHashOf("sample"), found.first().callSite!!.packageHash)
		assertEquals("title", found.first().parameters.toMap()["text"])
		host.dispose()
	}

	@Test
	fun `lines are right for content that appears in a recomposition`() {
		InspectorHooks.current = object : InspectorHooks {}
		val shown = mutableStateOf(false)
		val host = CompositionHost { Later(shown.value, "label") }
		host.layout(100, 100)
		shown.value = true
		host.layout(100, 100)

		assertEquals(lines.getValue("later"), host.inspect()!!.userCall(host.rootNode.column())!!.callSite!!.line)
		host.dispose()
	}

	@Test
	fun `the path to a node goes through the enclosing composables`() {
		InspectorHooks.current = object : InspectorHooks {}
		val host = CompositionHost { Labelled("title", 0) }
		host.layout(100, 100)
		val path = host.inspect()!!.pathTo(host.rootNode.column().children.first()).map { it.name }

		assertEquals(listOf("Labelled", "Column", "Text"), path.distinct())
		val labelled = host.inspect()!!.pathTo(host.rootNode.column()).first { it.name == "Labelled" }
		assertEquals(listOf("name" to "title", "rows" to 0), labelled.parameters)
		host.dispose()
	}

	@Test
	fun `nodes expose their layout data and modifiers`() {
		val host = CompositionHost { Labelled("title", 0) }
		host.layout(100, 100)
		val column = host.rootNode.column()

		assertEquals(listOf(5, 6, 5, 6), column.padding.run {
			listOf(calculateLeftPadding(), calculateTopPadding(), calculateRightPadding(), calculateBottomPadding())
		})
		assertEquals(
			listOf("padding(all=4)", "background(color=#FF000000)", "padding(horizontal=1, vertical=2)"),
			column.modifierElements.map { it.describe() }
		)
		assertNotNull(column.lastConstraints)
		assertEquals(column.measuredSize.width - 10, column.contentBoundsInRoot.width)
		assertEquals(5, column.contentBoundsInRoot.left)
		host.dispose()
	}

	@Test
	fun `hooks report insertions, updates, removals and layout`() {
		val recorder = Recorder()
		InspectorHooks.current = recorder
		val rows = mutableStateOf(2)
		val name = mutableStateOf("title")
		val host = CompositionHost { Labelled(name.value, rows.value) }
		host.layout(100, 100)
		assertEquals(6, recorder.inserted)
		assertEquals(1, recorder.layouts)
		assertTrue(recorder.measured >= 7)
		val updates = recorder.updated

		rows.value = 1
		host.layout(100, 100)

		assertEquals(1, recorder.removed)
		// Only a row went away: no node has anything new
		assertEquals(updates, recorder.updated)

		name.value = "another"
		host.layout(100, 100)
		assertTrue(recorder.updated > updates)
		assertEquals(3, recorder.layouts)
		host.dispose()
	}

	@Test
	fun `a composition can stay out of inspection`() {
		val recorder = Recorder()
		InspectorHooks.current = recorder
		val host = CompositionHost(inspectable = false) { Labelled("title", 1) }
		host.layout(100, 100)

		assertNull(host.inspect())
		assertEquals(listOf(0, 0, 0, 0), listOf(recorder.inserted, recorder.updated, recorder.measured, recorder.layouts))
		assertEquals(recorder, InspectorHooks.current)
		host.dispose()
	}

	@Test
	fun `without hooks nothing is recorded`() {
		val host = CompositionHost { Labelled("title", 0) }
		assertNull(host.inspect())
		host.dispose()
	}
}
