package dev.pandasystems.pandalib.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.emitNode
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.node.UiNode
import kotlinx.coroutines.awaitCancellation
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ApplierTest {
	private fun CompositionHost.column(): UiNode = rootNode.children.single()

	private fun UiNode.widths() = children.map { it.width }

	@Test
	fun `children are inserted, moved and removed in place, keeping their nodes`() {
		val items = mutableStateOf(listOf(1, 2, 3, 4))
		val host = CompositionHost {
			Column {
				for (item in items.value) key(item) { Spacer(Modifier.size(item, 1)) }
			}
		}
		host.layout(100, 100)
		val column = host.column()
		val byWidth = column.children.associateBy { it.width }

		items.value = listOf(4, 5, 1, 3)
		host.layout(100, 100)

		assertEquals(listOf(4, 5, 1, 3), column.widths())
		for (child in column.children) {
			assertSame(column, child.parent)
			assertTrue(child.isAttached)
			if (child.width != 5) assertSame(byWidth[child.width], child)
		}
		val removed = byWidth.getValue(2)
		assertNull(removed.parent)
		assertFalse(removed.isAttached)
		host.dispose()
	}

	@Test
	fun `the update block runs when the node is created and again on recomposition`() {
		val label = mutableStateOf("a")
		val seen = mutableListOf<String>()
		val host = CompositionHost {
			val text = label.value
			emitNode("Leaf") { seen += text }
		}
		assertEquals(listOf("a"), seen)
		label.value = "b"
		host.frame()
		assertEquals(listOf("a", "b"), seen)
		host.dispose()
	}

	@Test
	fun `disposing detaches every node and cancels effects`() {
		var cancelled = false
		val host = CompositionHost {
			Column { Spacer() }
			LaunchedEffect(Unit) {
				try {
					awaitCancellation()
				} finally {
					cancelled = true
				}
			}
		}
		val column = host.column()
		host.dispose()
		assertFalse(column.isAttached)
		assertTrue(host.rootNode.children.isEmpty())
		assertTrue(cancelled)
	}

	@Test
	fun `state written on another thread is applied on the frame thread`() {
		val width = mutableStateOf(1)
		val composedOn = mutableListOf<Pair<Thread, Int>>()
		val host = CompositionHost {
			composedOn += Thread.currentThread() to width.value
			Spacer(Modifier.size(width.value, 1))
		}
		thread { width.value = 7 }.join()
		thread { Snapshot.withMutableSnapshot { width.value = 9 } }.join()
		assertEquals(1, composedOn.size)

		host.layout(100, 100)

		assertEquals(Thread.currentThread() to 9, composedOn.last())
		assertEquals(9, host.rootNode.children.single().width)
		host.dispose()
	}

	@Test
	fun `an error during recomposition kills the composition and keeps being reported`() {
		val broken = mutableStateOf(false)
		val host = CompositionHost {
			if (broken.value) error("boom")
			Spacer()
		}
		broken.value = true
		assertEquals("boom", assertFails { host.frame() }.message)
		assertEquals("boom", assertFails { host.layout(10, 10) }.message)
		host.dispose()
	}

	@Test
	fun `an error in an effect kills the composition`() {
		val failing = mutableStateOf(false)
		val host = CompositionHost {
			if (failing.value) LaunchedEffect(Unit) { error("effect") }
		}
		failing.value = true
		assertEquals("effect", assertFails { host.frame(); host.frame() }.message)
		host.dispose()
	}

	@Test
	fun `an error in the first composition is thrown to the caller`() {
		assertEquals("early", assertFails { CompositionHost { error("early") } }.message)
	}

	@Test
	fun `UI code may dispose its own host during a frame`() {
		val close = mutableStateOf(false)
		var host: CompositionHost? = null
		host = CompositionHost {
			val closing = close.value
			SideEffect { if (closing) host!!.dispose() }
			Spacer()
		}
		close.value = true
		host.layout(10, 10)
		assertTrue(host.rootNode.children.isEmpty())
	}
}
