// Its own package: the inspector tells user code from library code by package.
package sample

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.inspector.SourceLocation
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorCommand
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorSession
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorModel
import dev.pandasystems.pandalib.ui.inspector.overlay.SourceNavigation
import dev.pandasystems.pandalib.ui.inspector.overlay.composableRows
import dev.pandasystems.pandalib.ui.inspector.overlay.details
import dev.pandasystems.pandalib.ui.inspector.overlay.nodeRows
import dev.pandasystems.pandalib.ui.inspector.overlay.overflowsParent
import dev.pandasystems.pandalib.ui.inspector.packageHashOf
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.offset
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.size
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Composable
private fun UiScope.Sample() {
	Column(Modifier.padding(2)) {
		Spacer(Modifier.size(20, 10))
		Box(Modifier.size(20, 10)) {
			Spacer(Modifier.offset(x = 15).size(10, 4))
		}
	}
}

class InspectorModelTest {
	private val model = InspectorModel()

	@BeforeTest
	fun install() {
		InspectorHooks.current = model
		model.recording = true
	}

	@AfterTest
	fun uninstall() {
		InspectorHooks.current = null
	}

	private fun show(): CompositionHost {
		val host = CompositionHost { Sample() }
		host.layout(100, 100)
		// Drawing reports the tree as on screen
		model.onDrawPass(host.rootNode)
		model.endFrame()
		return host
	}

	private val CompositionHost.column get() = rootNode.children.single()
	private val CompositionHost.box get() = column.children[1]
	private val CompositionHost.inner get() = box.children.single()

	@Test
	fun `picking finds the topmost node and walking goes up and back down`() {
		val host = show()
		assertSame(host.column.children[0], model.pick(5.0, 5.0))
		assertSame(host.column, model.pick(1.0, 1.0))
		assertNull(model.pick(90.0, 90.0))

		model.select(model.pick(5.0, 15.0))
		assertSame(host.box, model.selected)
		model.selectParent()
		assertSame(host.column, model.selected)
		model.selectParent()
		assertSame(host.column, model.selected)
		model.selectChild()
		assertSame(host.box, model.selected)
		host.dispose()
	}

	@Test
	fun `the selection is found again in the composition that replaces it`() {
		val first = show()
		model.select(first.inner)
		first.dispose()

		model.endFrame()
		assertNull(model.selected)

		val second = show()
		assertNotSame(first.rootNode, second.rootNode)
		assertSame(second.inner, model.selected)
		second.dispose()
	}

	@Test
	fun `trees and details describe the nodes`() {
		val host = show()
		model.select(host.inner)

		assertEquals(listOf(0, 1, 1, 2), nodeRows(model).map { it.depth })
		assertEquals(host.inner, nodeRows(model).single { it.selected }.node)
		val calls = composableRows(model)
		assertTrue(calls.first().label.startsWith("Sample"))
		assertTrue(calls.single { it.selected }.label.startsWith("Spacer"))

		val details = details(model, host.inner)
		assertEquals("Spacer", details.first())
		assertTrue(details.any { it.startsWith("InspectorModelTest.kt:") }, details.toString())
		assertTrue(details.any { it.startsWith("constraints w ") })
		assertTrue("  size(width=10, height=4)" in details, details.toString())
		host.dispose()
	}

	@Test
	fun `snapshots are plain values and commands act on what they showed`() {
		val host = show()
		val session = InspectorSession(model)
		val first = session.snapshot(null)
		assertEquals(listOf(0, 1, 1, 2), first.rows.map { it.depth })
		assertEquals(-1, first.selected)

		assertTrue(session.execute(InspectorCommand.Select(first.rows[3].id)))
		assertSame(host.inner, model.selected)
		val second = session.snapshot(null)
		assertEquals(3, second.selected)
		assertEquals("Spacer", second.details.first())
		assertEquals(second, session.snapshot(null), "nothing changed, so nothing to send")

		session.execute(InspectorCommand.ShowBoundaries(true))
		session.execute(InspectorCommand.ComposableTree(true))
		val third = session.snapshot(null)
		assertTrue(third.showBoundaries && third.composableTree)
		assertEquals(third.rows.size, third.rows.map { it.id }.toSet().size, "every line has its own id")
		assertFalse(session.execute(InspectorCommand.Close), "left to the platform")
		host.dispose()
	}

	@Test
	fun `a child reaching outside its parent overflows`() {
		val host = show()
		assertTrue(overflowsParent(host.inner))
		assertFalse(overflowsParent(host.box))
		assertFalse(overflowsParent(host.column))
		host.dispose()
	}

	@Test
	fun `changes are counted per node while recording`() {
		val host = show()
		assertNotNull(model.statsOf(host.box).changedAt)
		assertTrue(model.statsOf(host.box).relayouts > 0)
		host.dispose()
	}

	@Test
	fun `source files are told apart by their package`() {
		val root = Files.createTempDirectory("sources").toFile()
		fun write(path: String, text: String) = File(root, path).apply { parentFile.mkdirs(); writeText(text) }
		write("a/Screen.kt", "package one.a\n")
		val wanted = write("with space/Screen.kt", "// comment\npackage one.b\n")
		write("build/Screen.kt", "package one.b\n")
		try {
			val location = SourceLocation("Screen.kt", 3, packageHashOf("one.b"))
			assertEquals(wanted, SourceNavigation.find(location, listOf(root)))
			assertNull(SourceNavigation.find(location.copy(packageHash = packageHashOf("one.c")), listOf(root)))

			val url = SourceNavigation.url(wanted, 3, 63342).toASCIIString()
			assertTrue(url.startsWith("http://localhost:63342/api/file/"), url)
			assertTrue(url.endsWith("with%20space/Screen.kt:3"), url)
		} finally {
			root.deleteRecursively()
		}
	}
}
