package dev.pandasystems.pandalib.ui.components.layout

import dev.pandasystems.pandalib.ui.dsl.emitGroup
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.ParentDataModifier
import dev.pandasystems.pandalib.ui.node.Measurable
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.MeasureResult
import dev.pandasystems.pandalib.ui.node.MeasureScope
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.ui.unit.Constraints

interface ColumnScope : UiScope {
	fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier {
		require(weight > 0f) { "invalid weight $weight; must be greater than zero" }
		return this then ColumnWeightModifier(weight, fill)
	}

	fun Modifier.align(alignment: Alignment.Horizontal): Modifier =
		this then ColumnAlignModifier(alignment)
}

internal object ColumnScopeInstance : ColumnScope

private data class ColumnWeightModifier(
	val weight: Float,
	val fill: Boolean
) : ParentDataModifier {
	override val debugName get() = "weight"
	override val debugProperties get() = mapOf("weight" to weight, "fill" to fill)

	override fun modifyParentData(parentData: Any?): Any {
		val existing = parentData as? RowColumnParentData
		return RowColumnParentData(
			weight = weight,
			fill = fill,
			crossAxisAlignment = existing?.crossAxisAlignment
		)
	}
}

private data class ColumnAlignModifier(
	val alignment: Alignment.Horizontal
) : ParentDataModifier {
	override val debugName get() = "align"
	override val debugProperties get() = mapOf("alignment" to alignment)

	override fun modifyParentData(parentData: Any?): Any {
		val existing = parentData as? RowColumnParentData
		return RowColumnParentData(
			weight = existing?.weight ?: 0f,
			fill = existing?.fill ?: true,
			crossAxisAlignment = CrossAxisAlignment { size, space -> alignment.align(size, space) }
		)
	}
}

private object ColumnTypeKey

@Composable
fun UiScope.Column(
	modifier: Modifier = Modifier,
	verticalArrangement: Arrangement.Vertical = Arrangement.Top,
	horizontalAlignment: Alignment.Horizontal = Alignment.Start,
	content: @Composable ColumnScope.() -> Unit = {}
) {
	val policy = remember(verticalArrangement, horizontalAlignment) {
		ColumnMeasurePolicy(verticalArrangement, horizontalAlignment)
	}
	emitGroup(
		typeKey = ColumnTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) {
		ColumnScopeInstance.content()
	}
}

private data class ColumnMeasurePolicy(
	val verticalArrangement: Arrangement.Vertical,
	val horizontalAlignment: Alignment.Horizontal
) : MeasurePolicy {
	override fun MeasureScope.measure(
		measurables: List<Measurable>,
		constraints: Constraints
	): MeasureResult = measureRowColumn(
		orientation = LayoutOrientation.Vertical,
		measurables = measurables,
		constraints = constraints,
		arrangementSpacing = verticalArrangement.spacing,
		arrange = { totalSize, sizes, outPositions ->
			verticalArrangement.arrange(totalSize, sizes, outPositions)
		},
		defaultCrossAlign = CrossAxisAlignment { size, space -> horizontalAlignment.align(size, space) }
	)
}
