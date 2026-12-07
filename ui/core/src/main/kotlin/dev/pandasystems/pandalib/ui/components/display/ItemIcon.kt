package dev.pandasystems.pandalib.ui.components.display

import dev.pandasystems.pandalib.ui.dsl.emitNode
import dev.pandasystems.pandalib.ui.dsl.LocalItemRenderer
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.tooltip
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.render.UiItem

private object ItemIconTypeKey

@Composable
fun UiScope.ItemIcon(
	item: UiItem,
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

	val renderer = LocalItemRenderer.current
	val lines = renderer.tooltip(item)
	val effectiveModifier = if (showTooltip && !item.isEmpty && lines != null) {
		modifier.tooltip { runCatching(lines).getOrDefault(emptyList()) }
	} else {
		modifier
	}

	emitNode(
		typeKey = ItemIconTypeKey,
		modifier = effectiveModifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			if (!item.isEmpty) {
				val ix = ((this.size.width - 16) / 2).coerceAtLeast(0)
				val iy = ((this.size.height - 16) / 2).coerceAtLeast(0)
				with(renderer) { draw(item, ix, iy, decorations, countText) }
			}
		}
	}
}
