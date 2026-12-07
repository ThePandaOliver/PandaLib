package dev.pandasystems.pandalib.ui.components.interactive

import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.render.UiCursor
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.input.UiSoundFeedback
import dev.pandasystems.pandalib.ui.input.focusable
import dev.pandasystems.pandalib.ui.input.onKeyEvent
import dev.pandasystems.pandalib.ui.input.pointerInput
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.drawBehind
import dev.pandasystems.pandalib.ui.modifier.sizeIn
import dev.pandasystems.pandalib.ui.render.PandaTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import kotlin.math.roundToInt

private const val SLIDER_HANDLE_WIDTH = 8
private const val SLIDER_DEFAULT_WIDTH = 150
private const val SLIDER_DEFAULT_HEIGHT = 20

@Composable
fun UiScope.Slider(
	value: Float,
	onValueChange: (Float) -> Unit,
	modifier: Modifier = Modifier,
	valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
	steps: Int = 0,
	enabled: Boolean = true,
	playReleaseSound: Boolean = true,
	label: ((Float) -> String)? = null
) {
	val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
	val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
	val fraction = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)

	fun applyNormalized(rawFraction: Float) {
		val f = rawFraction.coerceIn(0f, 1f)
		val snappedFraction = if (steps > 0) {
			val divisions = steps + 1
			(f * divisions).roundToInt().toFloat() / divisions
		} else {
			f
		}
		val mapped = valueRange.start + snappedFraction * span
		onValueChange(mapped.coerceIn(valueRange.start, valueRange.endInclusive))
	}

	Box(
		modifier = modifier,
		contentAlignment = Alignment.Center,
		propagateMinConstraints = true
	) {
		var hovered by remember { mutableStateOf(false) }
		var dragging by remember { mutableStateOf(false) }
		var focused by remember { mutableStateOf(false) }

		val highlighted = enabled && (hovered || dragging || focused)
		val trackSprite = if (highlighted) PandaTheme.Sprites.SliderTrackHighlighted else PandaTheme.Sprites.SliderTrack
		val handleSprite = if (highlighted) PandaTheme.Sprites.SliderHandleHighlighted else PandaTheme.Sprites.SliderHandle

		Box(
			modifier = Modifier
				.sizeIn(minWidth = SLIDER_DEFAULT_WIDTH, minHeight = SLIDER_DEFAULT_HEIGHT)
				.focusable(enabled = enabled) { focused = it }
				.onKeyEvent { event ->
					if (!enabled || !event.isDown) return@onKeyEvent false
					val stepFraction = if (steps > 0) 1f / (steps + 1) else 0.05f
					when (event.key) {
						Keys.LEFT -> {
							applyNormalized(fraction - stepFraction)
							true
						}
						Keys.RIGHT -> {
							applyNormalized(fraction + stepFraction)
							true
						}
						else -> false
					}
				}
				.pointerInput(
					cursorType = if (enabled) UiCursor.ResizeHorizontal else null,
					onHoverChanged = { hovered = it },
					onPointerEvent = { event, bounds ->
						if (!enabled) return@pointerInput false
						val usableWidth = (bounds.width - SLIDER_HANDLE_WIDTH).coerceAtLeast(1)
						when (event) {
							is PointerEvent.Press -> {
								if (event.button == MouseButtons.LEFT) {
									dragging = true
									val norm = ((event.x - (bounds.left + SLIDER_HANDLE_WIDTH / 2.0)) / usableWidth).toFloat()
									applyNormalized(norm)
									true
								} else {
									false
								}
							}
							is PointerEvent.Drag -> {
								if (dragging && event.button == MouseButtons.LEFT) {
									val norm = ((event.x - (bounds.left + SLIDER_HANDLE_WIDTH / 2.0)) / usableWidth).toFloat()
									applyNormalized(norm)
									true
								} else {
									false
								}
							}
							is PointerEvent.Release -> {
								if (dragging && event.button == MouseButtons.LEFT) {
									dragging = false
									if (playReleaseSound) UiSoundFeedback.playClick()
									true
								} else {
									false
								}
							}
							else -> false
						}
					}
				)
				.drawBehind {
					val tint = if (enabled) -1 else 0x88FFFFFF.toInt()
					drawSprite(trackSprite, 0, 0, size.width, size.height, tint)
					val handleX = ((size.width - SLIDER_HANDLE_WIDTH).coerceAtLeast(0) * fraction).roundToInt()
					drawSprite(handleSprite, handleX, 0, SLIDER_HANDLE_WIDTH, size.height, tint)
				},
			contentAlignment = Alignment.Center
		) {
			if (label != null) {
				Text(
					text = label(clamped),
					color = if (enabled) PandaTheme.Colors.TextPrimary else PandaTheme.Colors.TextDisabled
				)
			}
		}
	}
}
