package dev.pandasystems.pandalib.testmod.ui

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
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.surface.ComposableScreen
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

object UiShowcaseState {
	val count = mutableStateOf(0)
	val enabled = mutableStateOf(true)
	val showHud = mutableStateOf(false)
	val sliderValue = mutableStateOf(0.4f)
	val text = mutableStateOf("Hello PandaLib")
}

fun createUiShowcaseScreen(): ComposableScreen {
	// A function reference (not a lambda) lets hot reload find this content again after a recompile.
	return ComposableScreen(title = Component.literal("PandaLib UI Showcase"), content = UiScope::UiShowcaseScreenContent)
}

fun UiScope.UiShowcaseScreenContent() {
	var count by remember { mutableStateOf(0) }
	var enabled by remember { mutableStateOf(true) }
	var showHud by remember { mutableStateOf(false) }
	var sliderValue by remember { mutableStateOf(0.4f) }
	var text by remember { mutableStateOf("Hello PandaLib") }
	val lazyState = rememberLazyListState(estimatedItemHeight = 18)

	val animatedProgress = animateFloatAsState(if (enabled) sliderValue else 0f)
	val badgeColor = animateColorAsState(
		if (enabled) PandaTheme.Colors.Primary else PandaTheme.Colors.SurfaceVariant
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
				Text("PandaLib Compose UI", color = PandaTheme.Colors.TextPrimary)
				Text("PandaLib Compose UI", color = PandaTheme.Colors.TextPrimary)
				Box(
					modifier = Modifier
						.background(badgeColor.value)
						.padding(horizontal = 6, vertical = 2)
				) {
					Text("#$count", color = PandaTheme.Colors.OnPrimary)
				}
			}

			HorizontalDivider()

			Row(
				horizontalArrangement = Arrangement.spacedBy(8),
				verticalAlignment = Alignment.CenterVertically
			) {
				ItemIcon(
					stack = ItemStack(Items.DIAMOND),
					modifier = Modifier.tooltip("Showcase Item")
				)
				Button(
					text = "Increment",
					onClick = { count++ },
					enabled = enabled
				)
				Checkbox(
					checked = enabled,
					onCheckedChange = { enabled = it },
					label = "Active"
				)
			}

			Checkbox(
				checked = showHud,
				onCheckedChange = { showHud = it },
				label = "Show Demo HUD Overlay"
			)

			Slider(
				value = sliderValue,
				onValueChange = { sliderValue = it },
				modifier = Modifier.fillMaxWidth(),
				enabled = enabled,
				label = { v -> "${(v * 100).toInt()}%" }
			)

			LinearProgressIndicator(
				progress = animatedProgress.value,
				modifier = Modifier.fillMaxWidth()
			)

			TextField(
				value = text,
				onValueChange = { text = it },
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

fun UiScope.UiShowcaseHudOverlay() {
	if (!UiShowcaseState.showHud.value) return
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
				"Count: ${UiShowcaseState.count.value}  Slider: ${(UiShowcaseState.sliderValue.value * 100).toInt()}%",
				color = PandaTheme.Colors.TextSecondary
			)
		}
	}
}
