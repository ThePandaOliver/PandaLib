package dev.pandasystems.pandalib.ui.components.display

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.tooltip
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.world.item.ItemStack

private object ItemIconTypeKey

fun UiScope.ItemIcon(
	stack: ItemStack,
	modifier: Modifier = Modifier,
	size: Int = 16,
	decorations: Boolean = true,
	countText: String? = null,
	showTooltip: Boolean = true
) {
	val policy = remember(size) {
		MeasurePolicy { _, constraints ->
			layout(
				constraints.constrainWidth(size),
				constraints.constrainHeight(size)
			) {}
		}
	}

	val effectiveModifier = if (showTooltip && !stack.isEmpty) {
		modifier.tooltip {
			runCatching {
				Screen.getTooltipFromItem(Minecraft.getInstance(), stack)
					.map { it.visualOrderText }
			}.getOrDefault(emptyList())
		}
	} else {
		modifier
	}

	emitNode(
		typeKey = ItemIconTypeKey,
		modifier = effectiveModifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			if (!stack.isEmpty) {
				val ix = ((this.size.width - 16) / 2).coerceAtLeast(0)
				val iy = ((this.size.height - 16) / 2).coerceAtLeast(0)
				drawItem(stack, ix, iy, decorations, countText)
			}
		}
	}
}
