package dev.pandasystems.pandalib.ui.components.interactive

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
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.sizeIn
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.ui.unit.PaddingValues

fun UiScope.Button(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	contentPadding: PaddingValues = PaddingValues(horizontal = 10, vertical = 5),
	playClickSound: Boolean = true,
	content: RowScope.() -> Unit
) {
	Box(modifier = modifier, propagateMinConstraints = true) {
		var hovered by remember { mutableStateOf(false) }
		var focused by remember { mutableStateOf(false) }

		val sprite = when {
			!enabled -> PandaTheme.Sprites.ButtonDisabled
			hovered || focused -> PandaTheme.Sprites.ButtonHighlighted
			else -> PandaTheme.Sprites.Button
		}

		Row(
			modifier = Modifier
				.sizeIn(minWidth = 32, minHeight = 20)
				.background(sprite)
				.focusable(enabled = enabled, focusOnClick = false) { focused = it }
				.onKeyEvent { event ->
					if (enabled && event.isDown && event.isSelection) {
						if (playClickSound) UiSoundFeedback.playClick()
						onClick()
						true
					} else {
						false
					}
				}
				.clickable(
					enabled = enabled,
					playClickSound = playClickSound,
					onHoverChanged = { hovered = it },
					onClick = onClick
				)
				.padding(contentPadding),
			horizontalArrangement = Arrangement.Center,
			verticalAlignment = Alignment.CenterVertically,
			content = content
		)
	}
}

fun UiScope.Button(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	contentPadding: PaddingValues = PaddingValues(horizontal = 10, vertical = 5),
	playClickSound: Boolean = true
) {
	Button(
		onClick = onClick,
		modifier = modifier,
		enabled = enabled,
		contentPadding = contentPadding,
		playClickSound = playClickSound
	) {
		Text(
			text = text,
			color = if (enabled) PandaTheme.Colors.TextPrimary else PandaTheme.Colors.TextDisabled
		)
	}
}
