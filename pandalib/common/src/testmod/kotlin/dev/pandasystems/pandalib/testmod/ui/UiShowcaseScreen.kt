package dev.pandasystems.pandalib.testmod.ui

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.animation.animateColorAsState
import dev.pandasystems.pandalib.ui.animation.animateFloatAsState
import dev.pandasystems.pandalib.ui.components.display.HorizontalDivider
import dev.pandasystems.pandalib.ui.components.display.ItemIcon
import dev.pandasystems.pandalib.ui.components.display.LinearProgressIndicator
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.interactive.Button
import dev.pandasystems.pandalib.ui.components.interactive.Checkbox
import dev.pandasystems.pandalib.ui.components.interactive.Slider
import dev.pandasystems.pandalib.ui.components.interactive.TextField
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.LazyColumn
import dev.pandasystems.pandalib.ui.components.layout.Row
import dev.pandasystems.pandalib.ui.components.layout.rememberLazyListState
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.tooltip
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.border
import dev.pandasystems.pandalib.ui.modifier.fillMaxSize
import dev.pandasystems.pandalib.ui.modifier.fillMaxWidth
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.modifier.width
import dev.pandasystems.pandalib.ui.render.UiItem
import dev.pandasystems.pandalib.ui.render.PandaTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement

/**
 * What the showcase shows, kept outside the composition: it survives closing the screen and a hot reload, and the HUD
 * reads the same values.
 */
class UiShowcaseState {
	var count by mutableStateOf(0)
	var enabled by mutableStateOf(true)
	var showHud by mutableStateOf(false)
	var sliderValue by mutableStateOf(0.4f)
	var text by mutableStateOf("Hello PandaLib")
}

@Composable
fun UiScope.UiShowcaseScreenContent(state: UiShowcaseState) {
	val lazyState = rememberLazyListState(estimatedItemHeight = 18)

	val animatedProgress = animateFloatAsState(if (state.enabled) state.sliderValue else 0f)
	val badgeColor = animateColorAsState(
		if (state.enabled) PandaTheme.Colors.Primary else PandaTheme.Colors.SurfaceVariant
	)

	Box(
		modifier = Modifier.fillMaxSize(),
		contentAlignment = Alignment.Center
	) {
		Column(
			modifier = Modifier
				.width(300)
				.background(PandaTheme.Colors.Surface)
				.border(1, PandaTheme.Colors.SurfaceBorder)
				.padding(12),
			verticalArrangement = Arrangement.spacedBy(8)
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically
			) {
				Text("PandaLib Compose UI", color = PandaTheme.Colors.TextPrimary)
				Box(
					modifier = Modifier
						.background(badgeColor.value)
						.padding(horizontal = 6, vertical = 2)
				) {
					Text("#${state.count}", color = PandaTheme.Colors.OnPrimary)
				}
			}

			HorizontalDivider()

			Row(
				horizontalArrangement = Arrangement.spacedBy(8),
				verticalAlignment = Alignment.CenterVertically
			) {
				ItemIcon(
					item = UiItem.of("diamond"),
					modifier = Modifier.tooltip("Showcase Item")
				)
				Button(
					text = "Increment",
					onClick = { state.count++ },
					enabled = state.enabled
				)
				Checkbox(
					checked = state.enabled,
					onCheckedChange = { state.enabled = it },
					label = "Active"
				)
			}

			Checkbox(
				checked = state.showHud,
				onCheckedChange = { state.showHud = it },
				label = "Show Demo HUD Overlay"
			)

			Slider(
				value = state.sliderValue,
				onValueChange = { state.sliderValue = it },
				modifier = Modifier.fillMaxWidth(),
				enabled = state.enabled,
				label = { v -> "${(v * 100).toInt()}%" }
			)

			LinearProgressIndicator(
				progress = animatedProgress.value,
				modifier = Modifier.fillMaxWidth()
			)

			TextField(
				value = state.text,
				onValueChange = { state.text = it },
				modifier = Modifier.fillMaxWidth(),
				placeholder = "Type something..."
			)

			LazyColumn(
				modifier = Modifier
					.size(276, 72)
					.background(PandaTheme.Colors.SurfaceVariant)
					.padding(4),
				state = lazyState,
				itemSpacing = 2
			) {
				items(40) { index ->
					Text("Virtualized Row #$index", color = PandaTheme.Colors.TextSecondary)
				}
			}
		}
	}
}

@Composable
fun UiScope.UiShowcaseHudOverlay(state: UiShowcaseState) {
	if (!state.showHud) return
	Box(
		modifier = Modifier
			.fillMaxSize()
			.padding(8),
		contentAlignment = Alignment.TopStart
	) {
		Column(
			modifier = Modifier
				.background(PandaTheme.Colors.Surface)
				.border(1, PandaTheme.Colors.Primary)
				.padding(horizontal = 8, vertical = 6),
			verticalArrangement = Arrangement.spacedBy(3)
		) {
			Text("PandaLib HUD", color = PandaTheme.Colors.TextPrimary)
			Text(
				"Count: ${state.count}  Slider: ${(state.sliderValue * 100).toInt()}%",
				color = PandaTheme.Colors.TextSecondary
			)
		}
	}
}

