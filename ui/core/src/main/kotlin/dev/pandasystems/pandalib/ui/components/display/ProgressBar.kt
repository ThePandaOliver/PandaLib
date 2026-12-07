package dev.pandasystems.pandalib.ui.components.display

import dev.pandasystems.pandalib.ui.dsl.emitNode
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.render.PandaTheme
import kotlin.math.roundToInt

private object ProgressBarTypeKey

@Composable
fun UiScope.LinearProgressIndicator(
	progress: Float,
	modifier: Modifier = Modifier,
	color: Int = PandaTheme.Colors.ProgressFill,
	trackColor: Int = PandaTheme.Colors.ProgressTrack,
	borderColor: Int = PandaTheme.Colors.SurfaceBorder,
	defaultWidth: Int = 120,
	defaultHeight: Int = 6
) {
	val clamped = progress.coerceIn(0f, 1f)
	val policy = remember(defaultWidth, defaultHeight) {
		MeasurePolicy { _, constraints ->
			val w = if (constraints.hasBoundedWidth) {
				constraints.constrainWidth(defaultWidth)
			} else {
				constraints.constrainWidth(defaultWidth)
			}
			val h = constraints.constrainHeight(defaultHeight)
			layout(w, h) {}
		}
	}
	emitNode(
		typeKey = ProgressBarTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			fillRect(0, 0, size.width, size.height, trackColor)
			val fillW = (size.width * clamped).roundToInt()
			if (fillW > 0) {
				fillRect(0, 0, fillW, size.height, color)
			}
			if (borderColor != 0) {
				drawBorder(0, 0, size.width, size.height, 1, borderColor)
			}
		}
	}
}
