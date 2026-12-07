package dev.pandasystems.pandalib.ui.components.display

import dev.pandasystems.pandalib.ui.dsl.emitNode
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.unit.Constraints

private object DividerTypeKey

@Composable
fun UiScope.HorizontalDivider(
	modifier: Modifier = Modifier,
	thickness: Int = 1,
	color: Int = PandaTheme.Colors.Divider
) {
	val policy = remember(thickness) {
		MeasurePolicy { _, constraints ->
			val w = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
			val h = constraints.constrainHeight(thickness.coerceAtLeast(1))
			layout(w, h) {}
		}
	}
	emitNode(
		typeKey = DividerTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			fillRect(0, 0, size.width, size.height, color)
		}
	}
}

@Composable
fun UiScope.VerticalDivider(
	modifier: Modifier = Modifier,
	thickness: Int = 1,
	color: Int = PandaTheme.Colors.Divider
) {
	val policy = remember(thickness) {
		MeasurePolicy { _, constraints ->
			val w = constraints.constrainWidth(thickness.coerceAtLeast(1))
			val h = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
			layout(w, h) {}
		}
	}
	emitNode(
		typeKey = DividerTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			fillRect(0, 0, size.width, size.height, color)
		}
	}
}
