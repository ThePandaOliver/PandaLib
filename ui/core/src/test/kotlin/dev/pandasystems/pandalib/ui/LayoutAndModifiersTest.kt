package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.Row
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.fillMaxHeight
import dev.pandasystems.pandalib.ui.modifier.fillMaxSize
import dev.pandasystems.pandalib.ui.modifier.fillMaxWidth
import dev.pandasystems.pandalib.ui.modifier.height
import dev.pandasystems.pandalib.ui.modifier.offset
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.modifier.width
import dev.pandasystems.pandalib.ui.modifier.wrapContentSize
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.ui.unit.Constraints
import dev.pandasystems.pandalib.ui.unit.IntRect
import kotlin.test.Test
import kotlin.test.assertEquals

class LayoutAndModifiersTest {
	@Test
	fun `Box aligns children and sizes matchParentSize children after siblings`() {
		val host = CompositionHost {
			Box(
				modifier = Modifier.size(100, 80),
				contentAlignment = Alignment.Center
			) {
				Spacer(Modifier.size(20, 10))
				Spacer(Modifier.align(Alignment.BottomEnd).size(16, 12))
				Spacer(Modifier.matchParentSize())
			}
		}

		host.layout(200, 200)
		val box = host.rootNode.children.single()
		assertEquals(100, box.width)
		assertEquals(80, box.height)

		val centered = box.children[0]
		assertEquals(IntRect.fromSize(40, 35, 20, 10), centered.boundsInRoot)

		val bottomEnd = box.children[1]
		assertEquals(IntRect.fromSize(84, 68, 16, 12), bottomEnd.boundsInRoot)

		val matched = box.children[2]
		assertEquals(IntRect.fromSize(0, 0, 100, 80), matched.boundsInRoot)

		host.dispose()
	}

	@Test
	fun `Row distributes weights, spacing, and cross-axis alignment`() {
		val host = CompositionHost {
			Row(
				modifier = Modifier.width(110).height(40),
				horizontalArrangement = Arrangement.spacedBy(5),
				verticalAlignment = Alignment.CenterVertically
			) {
				Spacer(Modifier.size(20, 10))
				Spacer(Modifier.weight(1f).height(20))
				Spacer(Modifier.weight(2f).fillMaxHeight())
			}
		}

		host.layout(300, 300)
		val row = host.rootNode.children.single()
		assertEquals(110, row.width)
		assertEquals(40, row.height)

		// Total spacing = 5 * 2 = 10; fixed child = 20; remaining = 80 -> 27 and 53
		val first = row.children[0]
		val second = row.children[1]
		val third = row.children[2]

		assertEquals(IntRect.fromSize(0, 15, 20, 10), first.boundsInRoot)
		assertEquals(IntRect.fromSize(25, 10, 27, 20), second.boundsInRoot)
		assertEquals(IntRect.fromSize(57, 0, 53, 40), third.boundsInRoot)

		host.dispose()
	}

	@Test
	fun `Column supports SpaceBetween and child horizontal alignment`() {
		val host = CompositionHost {
			Column(
				modifier = Modifier.size(100, 90),
				verticalArrangement = Arrangement.SpaceBetween,
				horizontalAlignment = Alignment.Start
			) {
				Spacer(Modifier.size(20, 10))
				Spacer(Modifier.align(Alignment.CenterHorizontally).size(30, 10))
				Spacer(Modifier.align(Alignment.End).size(20, 10))
			}
		}

		host.layout(100, 90)
		val col = host.rootNode.children.single()
		assertEquals(IntRect.fromSize(0, 0, 20, 10), col.children[0].boundsInRoot)
		assertEquals(IntRect.fromSize(35, 40, 30, 10), col.children[1].boundsInRoot)
		assertEquals(IntRect.fromSize(80, 80, 20, 10), col.children[2].boundsInRoot)

		host.dispose()
	}

	@Test
	fun `padding, offset, and wrapContentSize compose in outer-to-inner modifier order`() {
		val host = CompositionHost {
			Box(modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center)) {
				Box(modifier = Modifier.padding(10).offset(4, 6)) {
					Spacer(Modifier.size(20, 10))
				}
			}
		}

		host.layout(200, 100)
		val outerBox = host.rootNode.children.single()
		val innerBox = outerBox.children.single()
		val leaf = innerBox.children.single()

		// innerBox is 20+20 = 40 wide, 10+20 = 30 tall, centered inside 200x100 -> (80, 35)
		assertEquals(IntRect.fromSize(80, 35, 40, 30), innerBox.boundsInRoot)
		// leaf is shifted by padding(10) + offset(4, 6) inside innerBox -> (80+14, 35+16)
		assertEquals(IntRect.fromSize(94, 51, 20, 10), leaf.boundsInRoot)

		host.dispose()
	}

	@Test
	fun `fillMaxWidth fraction constrains child relative to available bounds`() {
		val host = CompositionHost {
			Box(modifier = Modifier.size(200, 100)) {
				Spacer(Modifier.fillMaxWidth(0.5f).height(25))
			}
		}

		host.layout(Constraints.fixed(200, 100))
		val leaf = host.rootNode.children.single().children.single()
		assertEquals(100, leaf.width)
		assertEquals(25, leaf.height)

		host.dispose()
	}
}
