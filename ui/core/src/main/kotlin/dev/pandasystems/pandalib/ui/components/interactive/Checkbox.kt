package dev.pandasystems.pandalib.ui.components.interactive

import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.components.display.Sprite
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Row
import dev.pandasystems.pandalib.ui.components.layout.RowScope
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.UiSoundFeedback
import dev.pandasystems.pandalib.ui.input.clickable
import dev.pandasystems.pandalib.ui.input.focusable
import dev.pandasystems.pandalib.ui.input.onKeyEvent
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.render.PandaTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement

@Composable
fun UiScope.Checkbox(
	checked: Boolean,
	onCheckedChange: (Boolean) -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	playClickSound: Boolean = true,
	label: (@Composable RowScope.() -> Unit)? = null
) {
	Box(modifier = modifier, propagateMinConstraints = true) {
		var hovered by remember { mutableStateOf(false) }
		var focused by remember { mutableStateOf(false) }

		val sprite = when {
			checked && (hovered || focused) && enabled -> PandaTheme.Sprites.CheckboxSelectedHighlighted
			checked -> PandaTheme.Sprites.CheckboxSelected
			(hovered || focused) && enabled -> PandaTheme.Sprites.CheckboxHighlighted
			else -> PandaTheme.Sprites.Checkbox
		}

		Row(
			modifier = Modifier
				.focusable(enabled = enabled, focusOnClick = false) { focused = it }
				.onKeyEvent { event ->
					if (enabled && event.isDown && event.isSelection) {
						if (playClickSound) UiSoundFeedback.playClick()
						onCheckedChange(!checked)
						true
					} else {
						false
					}
				}
				.clickable(
					enabled = enabled,
					playClickSound = playClickSound,
					onHoverChanged = { hovered = it },
					onClick = { onCheckedChange(!checked) }
				),
			horizontalArrangement = Arrangement.spacedBy(6),
			verticalAlignment = Alignment.CenterVertically
		) {
			Sprite(
				sprite = sprite,
				modifier = Modifier.size(17, 17),
				tint = if (enabled) -1 else 0x88FFFFFF.toInt()
			)
			if (label != null) {
				label()
			}
		}
	}
}

@Composable
fun UiScope.Checkbox(
	checked: Boolean,
	onCheckedChange: (Boolean) -> Unit,
	label: String,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	playClickSound: Boolean = true
) {
	Checkbox(
		checked = checked,
		onCheckedChange = onCheckedChange,
		modifier = modifier,
		enabled = enabled,
		playClickSound = playClickSound
	) {
		Text(
			text = label,
			color = if (enabled) PandaTheme.Colors.TextPrimary else PandaTheme.Colors.TextDisabled
		)
	}
}
