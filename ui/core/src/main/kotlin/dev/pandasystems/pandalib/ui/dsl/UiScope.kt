package dev.pandasystems.pandalib.ui.dsl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReusableComposeNode
import androidx.compose.runtime.Stable
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.UiApplier
import dev.pandasystems.pandalib.ui.node.UiNode

/**
 * The receiver of every UI function and content block:
 *
 * ```kotlin
 * @Composable
 * fun UiScope.Greeting(name: String) { Text("Hello $name") }
 * ```
 *
 * State, effects and composition locals are Compose's own, from `androidx.compose.runtime`.
 */
@UiDsl
@Stable
interface UiScope

internal object UiScopeInstance : UiScope

/** Emits a leaf node. [update] runs on the node every time this call is recomposed. */
@Composable
fun UiScope.emitNode(
	typeKey: Any,
	modifier: Modifier = Modifier,
	measurePolicy: MeasurePolicy = UiNode.EmptyMeasurePolicy,
	update: (UiNode) -> Unit = {}
) {
	ReusableComposeNode<UiNode, UiApplier>(
		factory = { UiNode(typeKey) },
		update = {
			set(measurePolicy) { this.measurePolicy = it }
			set(modifier) { this.modifier = it }
			reconcile {
				this.typeKey = typeKey
				update(this)
			}
		}
	)
}

/** Emits a node whose children are what [content] emits. */
@Composable
fun UiScope.emitGroup(
	typeKey: Any,
	modifier: Modifier = Modifier,
	measurePolicy: MeasurePolicy,
	update: (UiNode) -> Unit = {},
	content: @Composable UiScope.() -> Unit
) {
	ReusableComposeNode<UiNode, UiApplier>(
		factory = { UiNode(typeKey) },
		update = {
			set(measurePolicy) { this.measurePolicy = it }
			set(modifier) { this.modifier = it }
			reconcile {
				this.typeKey = typeKey
				update(this)
			}
		},
		content = { UiScopeInstance.content() }
	)
}
