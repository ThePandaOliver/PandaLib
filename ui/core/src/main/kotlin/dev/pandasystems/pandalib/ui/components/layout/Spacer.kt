package dev.pandasystems.pandalib.ui.components.layout

import dev.pandasystems.pandalib.ui.dsl.emitNode
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy

private object SpacerTypeKey

private val SpacerMeasurePolicy = MeasurePolicy { _, constraints ->
	val width = if (constraints.hasFixedWidth) constraints.minWidth else constraints.minWidth
	val height = if (constraints.hasFixedHeight) constraints.minHeight else constraints.minHeight
	layout(width, height) {}
}

@Composable
fun UiScope.Spacer(modifier: Modifier = Modifier) {
	emitNode(
		typeKey = SpacerTypeKey,
		modifier = modifier,
		measurePolicy = SpacerMeasurePolicy
	)
}
