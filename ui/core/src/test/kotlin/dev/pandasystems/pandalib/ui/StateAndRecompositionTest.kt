package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.state.RememberObserver
import dev.pandasystems.pandalib.ui.state.derivedStateOf
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.neverEqualPolicy
import dev.pandasystems.pandalib.ui.state.referentialEqualityPolicy
import dev.pandasystems.pandalib.ui.state.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StateAndRecompositionTest {
	@Test
	fun `selective recomposition only re-executes the scope that read the mutated state`() {
		val parentState = mutableStateOf("initial")
		val childState = mutableStateOf(0)

		var parentExecutions = 0
		var childAExecutions = 0
		var childBExecutions = 0

		val host = CompositionHost {
			parentExecutions++
			val parentRead = parentState.value
			Column {
				childAExecutions++
				Spacer(Modifier.size(parentRead.length))
			}
			Box {
				childBExecutions++
				Spacer(Modifier.size(childState.value))
			}
		}

		assertEquals(1, parentExecutions)
		assertEquals(1, childAExecutions)
		assertEquals(1, childBExecutions)

		// Mutating childState should only recompose Box (childB), not parent or childA
		childState.value = 10
		assertTrue(host.recomposeIfNeeded())
		assertEquals(1, parentExecutions)
		assertEquals(1, childAExecutions)
		assertEquals(2, childBExecutions)

		// Writing the same value should not trigger recomposition
		childState.value = 10
		assertFalse(host.recomposeIfNeeded())

		// Mutating parentState recomposes parent and its inline children
		parentState.value = "updated"
		assertTrue(host.recomposeIfNeeded())
		assertEquals(2, parentExecutions)
		assertEquals(2, childAExecutions)
		assertEquals(3, childBExecutions)

		host.dispose()
	}

	@Test
	fun `derivedStateOf avoids downstream recomposition when derived output stays equal`() {
		val counter = mutableStateOf(1)
		val isLarge = derivedStateOf { counter.value >= 10 }
		var scopeExecutions = 0

		val host = CompositionHost {
			scopeExecutions++
			Spacer(Modifier.size(if (isLarge.value) 20 else 5))
		}

		assertEquals(1, scopeExecutions)

		// 1 -> 2 keeps isLarge == false, so scope should NOT recompose
		counter.value = 2
		assertFalse(host.recomposeIfNeeded())
		assertEquals(1, scopeExecutions)

		// 2 -> 10 flips isLarge to true, so scope SHOULD recompose
		counter.value = 10
		assertTrue(host.recomposeIfNeeded())
		assertEquals(2, scopeExecutions)

		// 10 -> 15 keeps isLarge == true, so scope should NOT recompose
		counter.value = 15
		assertFalse(host.recomposeIfNeeded())
		assertEquals(2, scopeExecutions)

		host.dispose()
	}

	@Test
	fun `remember preserves state and forgets old RememberObserver on key change`() {
		val keyState = mutableStateOf("a")
		val forgotten = mutableListOf<String>()
		val remembered = mutableListOf<String>()
		val seenTokens = mutableListOf<Any>()

		val host = CompositionHost {
			val k = keyState.value
			val stable = remember { Any() }
			seenTokens += stable

			val observer = remember(k) {
				object : RememberObserver {
					override fun onRemembered() {
						remembered += k
					}

					override fun onForgotten() {
						forgotten += k
					}

					override fun onAbandoned() = Unit
				}
			}
			Spacer(Modifier.size(observer.hashCode().and(0) + 1))
		}

		assertEquals(listOf("a"), remembered)
		assertTrue(forgotten.isEmpty())

		keyState.value = "b"
		host.recomposeIfNeeded()

		assertSame(seenTokens[0], seenTokens[1])
		assertEquals(listOf("a", "b"), remembered)
		assertEquals(listOf("a"), forgotten)

		host.dispose()
		assertEquals(listOf("a", "b"), forgotten)
	}

	@Test
	fun `key preserves child node identity and remembered state across list reordering and removal`() {
		val items = mutableStateOf(listOf("alpha", "beta", "gamma"))
		val disposals = mutableListOf<String>()

		val host = CompositionHost {
			Column {
				for (item in items.value) {
					key(item) {
						var tag by remember { mutableStateOf(item.uppercase()) }
						DisposableEffect(item) {
							onDispose { disposals += item }
						}
						Spacer(Modifier.size(tag.length))
					}
				}
			}
		}

		val columnNode = host.rootNode.children.single()
		val initialNodes = columnNode.children.toList()
		assertEquals(3, initialNodes.size)

		// Reorder and remove "beta"
		items.value = listOf("gamma", "alpha")
		host.recomposeIfNeeded()

		val updatedNodes = columnNode.children.toList()
		assertEquals(2, updatedNodes.size)
		assertSame(initialNodes[2], updatedNodes[0])
		assertSame(initialNodes[0], updatedNodes[1])
		assertEquals(listOf("beta"), disposals)

		host.dispose()
		assertEquals(setOf("alpha", "beta", "gamma"), disposals.toSet())
	}

	@Test
	fun `LaunchedEffect cancels coroutine when key changes or host disposes`() {
		val keyState = mutableStateOf(1)
		var cancellations = 0
		var started = 0

		val host = CompositionHost(coroutineContext = Dispatchers.Unconfined) {
			val k = keyState.value
			LaunchedEffect(k) {
				started++
				try {
					delay(60_000)
				} catch (e: CancellationException) {
					cancellations++
					throw e
				}
			}
		}

		assertEquals(1, started)
		assertEquals(0, cancellations)

		keyState.value = 2
		host.recomposeIfNeeded()
		assertEquals(2, started)
		assertEquals(1, cancellations)

		host.dispose()
		assertEquals(2, cancellations)
	}

	@Test
	fun `mutation policies respect referential and never-equal semantics`() {
		val listA = listOf(1, 2)
		val listB = listOf(1, 2)

		val refState = mutableStateOf(listA, referentialEqualityPolicy())
		var refInvalidations = 0
		val neverState = mutableStateOf(1, neverEqualPolicy())
		var neverInvalidations = 0

		val host = CompositionHost {
			Box {
				refState.value
				refInvalidations++
			}
			Box {
				neverState.value
				neverInvalidations++
			}
		}

		refState.value = listA
		assertFalse(host.recomposeIfNeeded())
		refState.value = listB // equal structurally, different reference
		assertTrue(host.recomposeIfNeeded())
		assertEquals(2, refInvalidations)

		neverState.value = 1
		assertTrue(host.recomposeIfNeeded())
		assertEquals(2, neverInvalidations)

		host.dispose()
	}
}
