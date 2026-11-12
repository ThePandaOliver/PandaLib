package dev.pandasystems.pandalib.ui.components.layout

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

interface RowScope : UiScope {
	fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier {
		require(weight > 0f) { "invalid weight $weight; must be greater than zero" }
		return this then RowWeightModifier(weight, fill)
	}

	fun Modifier.align(alignment: Alignment.Vertical): Modifier =
		this then RowAlignModifier(alignment)
}

private class RowScopeInstance(private val delegate: UiScope) : RowScope, UiScope by delegate

private data class RowWeightModifier(
	val weight: Float,
	val fill: Boolean
) : ParentDataModifier {
	override fun modifyParentData(parentData: Any?): Any {
		val existing = parentData as? RowColumnParentData
		return RowColumnParentData(
			weight = weight,
			fill = fill,
			crossAxisAlignment = existing?.crossAxisAlignment
		)
	}
}

private data class RowAlignModifier(
	val alignment: Alignment.Vertical
) : ParentDataModifier {
	override fun modifyParentData(parentData: Any?): Any {
		val existing = parentData as? RowColumnParentData
		return RowColumnParentData(
			weight = existing?.weight ?: 0f,
			fill = existing?.fill ?: true,
			crossAxisAlignment = CrossAxisAlignment { size, space -> alignment.align(size, space) }
		)
	}
}

private object RowTypeKey

fun UiScope.Row(
	modifier: Modifier = Modifier,
	horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
	verticalAlignment: Alignment.Vertical = Alignment.Top,
	content: RowScope.() -> Unit = {}
) {
	val policy = remember(horizontalArrangement, verticalAlignment) {
		RowMeasurePolicy(horizontalArrangement, verticalAlignment)
	}
	emitGroup(
		typeKey = RowTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) {
		RowScopeInstance(this).content()
	}
}

private data class RowMeasurePolicy(
	val horizontalArrangement: Arrangement.Horizontal,
	val verticalAlignment: Alignment.Vertical
) : MeasurePolicy {
	override fun MeasureScope.measure(
		measurables: List<Measurable>,
		constraints: Constraints
	): MeasureResult = measureRowColumn(
		orientation = LayoutOrientation.Horizontal,
		measurables = measurables,
		constraints = constraints,
		arrangementSpacing = horizontalArrangement.spacing,
		arrange = { totalSize, sizes, outPositions ->
			horizontalArrangement.arrange(totalSize, sizes, outPositions)
		},
		defaultCrossAlign = CrossAxisAlignment { size, space -> verticalAlignment.align(size, space) }
	)
}
