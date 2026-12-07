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
import dev.pandasystems.pandalib.ui.node.Placeable
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Constraints
import dev.pandasystems.pandalib.ui.unit.IntSize
import kotlin.math.max

interface BoxScope : UiScope {
	fun Modifier.align(alignment: Alignment): Modifier =
		this then BoxChildDataModifier(alignment = alignment)

	fun Modifier.matchParentSize(): Modifier =
		this then BoxChildDataModifier(matchParentSize = true)
}

internal object BoxScopeInstance : BoxScope

private data class BoxChildData(
	val alignment: Alignment? = null,
	val matchParentSize: Boolean = false
)

private data class BoxChildDataModifier(
	val alignment: Alignment? = null,
	val matchParentSize: Boolean = false
) : ParentDataModifier {
	override val debugName get() = if (matchParentSize) "matchParentSize" else "align"
	override val debugProperties get() = alignment?.let { mapOf("alignment" to it) } ?: emptyMap()

	override fun modifyParentData(parentData: Any?): Any {
		val existing = parentData as? BoxChildData
		return BoxChildData(
			alignment = alignment ?: existing?.alignment,
			matchParentSize = matchParentSize || (existing?.matchParentSize == true)
		)
	}
}

private object BoxTypeKey

@Composable
fun UiScope.Box(
	modifier: Modifier = Modifier,
	contentAlignment: Alignment = Alignment.TopStart,
	propagateMinConstraints: Boolean = false,
	content: @Composable BoxScope.() -> Unit = {}
) {
	val policy = remember(contentAlignment, propagateMinConstraints) {
		BoxMeasurePolicy(contentAlignment, propagateMinConstraints)
	}
	emitGroup(
		typeKey = BoxTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) {
		BoxScopeInstance.content()
	}
}

private data class BoxMeasurePolicy(
	val contentAlignment: Alignment,
	val propagateMinConstraints: Boolean
) : MeasurePolicy {
	override fun MeasureScope.measure(
		measurables: List<Measurable>,
		constraints: Constraints
	): MeasureResult {
		if (measurables.isEmpty()) {
			return layout(constraints.minWidth, constraints.minHeight) {}
		}

		val childConstraints = if (propagateMinConstraints) {
			constraints
		} else {
			constraints.copy(minWidth = 0, minHeight = 0)
		}

		val placeables = arrayOfNulls<Placeable>(measurables.size)
		var hasMatchParent = false
		var boxWidth = constraints.minWidth
		var boxHeight = constraints.minHeight

		for (i in measurables.indices) {
			val measurable = measurables[i]
			val data = measurable.parentData as? BoxChildData
			if (data?.matchParentSize == true) {
				hasMatchParent = true
			} else {
				val placeable = measurable.measure(childConstraints)
				placeables[i] = placeable
				boxWidth = max(boxWidth, placeable.width)
				boxHeight = max(boxHeight, placeable.height)
			}
		}

		boxWidth = constraints.constrainWidth(boxWidth)
		boxHeight = constraints.constrainHeight(boxHeight)

		if (hasMatchParent) {
			val matchConstraints = Constraints.fixed(boxWidth, boxHeight)
			for (i in measurables.indices) {
				if (placeables[i] == null) {
					placeables[i] = measurables[i].measure(matchConstraints)
				}
			}
		}

		val space = IntSize(boxWidth, boxHeight)
		return layout(boxWidth, boxHeight) {
			for (i in measurables.indices) {
				val placeable = placeables[i] ?: continue
				val data = measurables[i].parentData as? BoxChildData
				val alignment = data?.alignment ?: contentAlignment
				val offset = alignment.align(IntSize(placeable.width, placeable.height), space)
				placeable.place(offset)
			}
		}
	}
}
