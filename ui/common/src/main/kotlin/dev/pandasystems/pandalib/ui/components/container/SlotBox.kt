package dev.pandasystems.pandalib.ui.components.container

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import dev.pandasystems.pandalib.ui.dsl.emitNode
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.Row
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.ui.mixin.SlotAccessor
import net.minecraft.world.inventory.Slot

private object SlotBoxTypeKey

internal class SlotBinding(val slot: Slot)

@Composable
fun UiScope.SlotBox(
	slot: Slot,
	modifier: Modifier = Modifier,
	size: Int = 18,
	drawBackground: Boolean = true
) {
	val policy = remember(size) {
		MeasurePolicy { _, constraints ->
			layout(
				constraints.constrainWidth(size),
				constraints.constrainHeight(size)
			) {}
		}
	}
	val binding = remember(slot) { SlotBinding(slot) }

	emitNode(
		typeKey = SlotBoxTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.tagSlotBinding(binding)
		node.drawCallback = if (drawBackground) {
			{
				drawSprite(PandaTheme.Sprites.Slot, 0, 0, this.size.width, this.size.height)
			}
		} else {
			null
		}
	}
}

@Composable
fun UiScope.SlotGrid(
	slots: List<Slot>,
	columns: Int,
	modifier: Modifier = Modifier,
	slotSize: Int = 18,
	spacing: Int = 0,
	drawBackground: Boolean = true
) {
	require(columns > 0) { "columns ($columns) must be > 0" }
	Column(
		modifier = modifier,
		verticalArrangement = Arrangement.spacedBy(spacing)
	) {
		var index = 0
		while (index < slots.size) {
			Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
				val end = (index + columns).coerceAtMost(slots.size)
				for (i in index until end) {
					key(slots[i]) {
						SlotBox(
							slot = slots[i],
							size = slotSize,
							drawBackground = drawBackground
						)
					}
				}
			}
			index += columns
		}
	}
}

/**
 * Renders a standard 3x9 player main inventory followed by a 1x9 hotbar (36 slots starting at [startIndex]).
 */
@Composable
fun UiScope.PlayerInventoryGrid(
	slots: List<Slot>,
	startIndex: Int = 0,
	modifier: Modifier = Modifier,
	slotSize: Int = 18,
	spacing: Int = 0,
	hotbarGap: Int = 4,
	drawBackground: Boolean = true
) {
	val endMain = (startIndex + 27).coerceAtMost(slots.size)
	val endHotbar = (startIndex + 36).coerceAtMost(slots.size)
	Column(
		modifier = modifier,
		verticalArrangement = Arrangement.spacedBy(hotbarGap)
	) {
		if (startIndex < endMain) {
			SlotGrid(
				slots = slots.subList(startIndex, endMain),
				columns = 9,
				slotSize = slotSize,
				spacing = spacing,
				drawBackground = drawBackground
			)
		}
		if (endMain < endHotbar) {
			SlotGrid(
				slots = slots.subList(endMain, endHotbar),
				columns = 9,
				slotSize = slotSize,
				spacing = spacing,
				drawBackground = drawBackground
			)
		}
	}
}

private val slotBindings = java.util.WeakHashMap<UiNode, SlotBinding>()

internal fun UiNode.tagSlotBinding(binding: SlotBinding) {
	slotBindings[this] = binding
}

internal fun defaultSlotPositionUpdater(slot: Slot, x: Int, y: Int) {
	val accessor = slot as SlotAccessor
	accessor.`pandalib$setX`(x)
	accessor.`pandalib$setY`(y)
}

internal fun syncContainerSlotPositions(
	root: UiNode,
	leftPos: Int,
	topPos: Int,
	positionUpdater: (Slot, Int, Int) -> Unit = ::defaultSlotPositionUpdater
) {
	val binding = slotBindings[root]
	if (binding != null) {
		val bounds = root.boundsInRoot
		val itemX = bounds.left + (bounds.width - 16) / 2 - leftPos
		val itemY = bounds.top + (bounds.height - 16) / 2 - topPos
		positionUpdater(binding.slot, itemX, itemY)
	}
	for (child in root.children) {
		syncContainerSlotPositions(child, leftPos, topPos, positionUpdater)
	}
}
