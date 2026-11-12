package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.container.PlayerInventoryGrid
import dev.pandasystems.pandalib.ui.components.container.SlotBox
import dev.pandasystems.pandalib.ui.components.container.SlotGrid
import dev.pandasystems.pandalib.ui.components.container.syncContainerSlotPositions
import dev.pandasystems.pandalib.ui.components.display.HorizontalDivider
import dev.pandasystems.pandalib.ui.components.display.LinearProgressIndicator
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.modifier.width
import dev.pandasystems.pandalib.ui.unit.Alignment
import net.minecraft.SharedConstants
import net.minecraft.world.Container
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import kotlin.test.Test
import kotlin.test.assertEquals

private class EmptyDummyContainer(private val size: Int) : Container {
	override fun getContainerSize(): Int = size
	override fun isEmpty(): Boolean = true
	override fun getItem(slot: Int): ItemStack = ItemStack.EMPTY
	override fun removeItem(slot: Int, amount: Int): ItemStack = ItemStack.EMPTY
	override fun removeItemNoUpdate(slot: Int): ItemStack = ItemStack.EMPTY
	override fun setItem(slot: Int, stack: ItemStack) = Unit
	override fun setChanged() = Unit
	override fun stillValid(player: Player): Boolean = true
	override fun clearContent() = Unit
}

class ContainerSlotLayoutTest {
	@Test
	fun `SlotGrid and PlayerInventoryGrid position vanilla Slot x and y coordinates`() {
		SharedConstants.tryDetectVersion()
		val container = EmptyDummyContainer(36)
		val slots = (0 until 36).map { idx -> Slot(container, idx, 0, 0) }
		val syncedPositions = HashMap<Slot, Pair<Int, Int>>()

		val host = CompositionHost {
			Box(modifier = Modifier.size(200, 200), contentAlignment = Alignment.TopStart) {
				PlayerInventoryGrid(
					slots = slots,
					modifier = Modifier.padding(left = 10, top = 20),
					slotSize = 18,
					spacing = 0,
					hotbarGap = 4
				)
			}
		}

		host.layout(200, 200)
		syncContainerSlotPositions(host.rootNode, leftPos = 0, topPos = 0) { slot, x, y ->
			syncedPositions[slot] = x to y
		}

		// First main inventory slot (col=0, row=0) -> Box pad (10,20), item centered (18-16)/2 = +1 -> (11, 21)
		assertEquals(11 to 21, syncedPositions[slots[0]])

		// Second main inventory slot (col=1, row=0) -> x = 10 + 18 + 1 = 29, y = 21
		assertEquals(29 to 21, syncedPositions[slots[1]])

		// First hotbar slot (index 27): below 3 rows (3*18 = 54) + hotbarGap (4) = 58 -> y = 20 + 58 + 1 = 79
		assertEquals(11 to 79, syncedPositions[slots[27]])

		host.dispose()
	}

	@Test
	fun `SlotBox respects leftPos and topPos offset when syncing`() {
		SharedConstants.tryDetectVersion()
		val container = EmptyDummyContainer(4)
		val slots = (0 until 4).map { idx -> Slot(container, idx, 0, 0) }
		val syncedPositions = HashMap<Slot, Pair<Int, Int>>()

		val host = CompositionHost {
			SlotGrid(
				slots = slots,
				columns = 2,
				modifier = Modifier.padding(8),
				slotSize = 18,
				spacing = 2
			)
		}

		host.layout(100, 100)
		syncContainerSlotPositions(host.rootNode, leftPos = 5, topPos = 3) { slot, x, y ->
			syncedPositions[slot] = x to y
		}

		// Slot 0 at (8,8), item offset +1 -> screen (9,9) minus leftPos/topPos -> (4, 6)
		assertEquals(4 to 6, syncedPositions[slots[0]])

		// Slot 3 (col=1, row=1) -> (8 + 20 + 1 - 5, 8 + 20 + 1 - 3) -> (24, 26)
		assertEquals(24 to 26, syncedPositions[slots[3]])

		host.dispose()
	}

	@Test
	fun `HorizontalDivider and LinearProgressIndicator measure cleanly`() {
		SharedConstants.tryDetectVersion()
		val host = CompositionHost {
			Column(modifier = Modifier.width(120)) {
				HorizontalDivider(thickness = 2)
				LinearProgressIndicator(progress = 0.5f)
				SlotBox(slot = Slot(EmptyDummyContainer(1), 0, 0, 0), size = 20)
			}
		}

		host.layout(120, 100)
		val rootCol = host.rootNode.children.single()
		assertEquals(120, rootCol.width)
		assertEquals(120, rootCol.children[0].width)
		assertEquals(2, rootCol.children[0].height)
		assertEquals(120, rootCol.children[1].width)
		assertEquals(6, rootCol.children[1].height)
		assertEquals(20, rootCol.children[2].width)
		assertEquals(20, rootCol.children[2].height)

		host.dispose()
	}
}
