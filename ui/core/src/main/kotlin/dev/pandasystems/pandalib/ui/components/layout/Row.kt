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

interface RowScope : UiScope {
	fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier {
		require(weight > 0f) { "invalid weight $weight; must be greater than zero" }
		return this then RowWeightModifier(weight, fill)
	}

	fun Modifier.align(alignment: Alignment.Vertical): Modifier =
		this then RowAlignModifier(alignment)
}

internal object RowScopeInstance : RowScope

private data class RowWeightModifier(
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

private data class RowAlignModifier(
	val alignment: Alignment.Vertical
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

private object RowTypeKey

@Composable
fun UiScope.Row(
	modifier: Modifier = Modifier,
	horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
	verticalAlignment: Alignment.Vertical = Alignment.Top,
	content: @Composable RowScope.() -> Unit = {}
) {
	val policy = remember(horizontalArrangement, verticalAlignment) {
		RowMeasurePolicy(horizontalArrangement, verticalAlignment)
	}
	emitGroup(
		typeKey = RowTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) {
		RowScopeInstance.content()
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
