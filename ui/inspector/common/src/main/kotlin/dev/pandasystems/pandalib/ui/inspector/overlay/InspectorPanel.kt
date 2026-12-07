package dev.pandasystems.pandalib.ui.inspector.overlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.LazyColumn
import dev.pandasystems.pandalib.ui.components.layout.Row
import dev.pandasystems.pandalib.ui.components.layout.ScrollableColumn
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.clickable
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.fillMaxHeight
import dev.pandasystems.pandalib.ui.modifier.fillMaxSize
import dev.pandasystems.pandalib.ui.modifier.fillMaxWidth
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.width
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement

/** What the in-game panel shows, held outside the composition. */
class PanelState {
	var snapshot by mutableStateOf(InspectorSnapshot())
	var onLeft by mutableStateOf(false)
}

private val Background = 0xF0141418.toInt()
private val Inset = 0xFF202028.toInt()
private val Accent = 0xFF3A6EE8.toInt()
private val Idle = 0xFF383844.toInt()

/** The in-game view: switches, the tree, and what is known about the selected node. */
@Composable
fun UiScope.InspectorPanel(state: PanelState, width: Int, send: (InspectorCommand) -> Unit) {
	val shown = state.snapshot
	Box(Modifier.fillMaxSize(), contentAlignment = if (state.onLeft) Alignment.TopStart else Alignment.TopEnd) {
		Column(
			Modifier.width(width).fillMaxHeight().background(Background).padding(3),
			verticalArrangement = Arrangement.spacedBy(3)
		) {
			Row(horizontalArrangement = Arrangement.spacedBy(2)) {
				Chip("Boxes", shown.showBoundaries) { send(InspectorCommand.ShowBoundaries(!shown.showBoundaries)) }
				Chip("Flash", shown.showFlashes) { send(InspectorCommand.ShowFlashes(!shown.showFlashes)) }
				Chip(if (shown.composableTree) "Calls" else "Nodes", true) {
					send(InspectorCommand.ComposableTree(!shown.composableTree))
				}
				Chip("Side", false) { state.onLeft = !state.onLeft }
			}
			Row(horizontalArrangement = Arrangement.spacedBy(2)) {
				Chip(if (shown.paused) "Resume" else "Pause", shown.paused) { send(InspectorCommand.Pause(!shown.paused)) }
				Chip("Step", false) { send(InspectorCommand.Step) }
				Chip("Slow", shown.slow) { send(InspectorCommand.SlowMotion(!shown.slow)) }
				Chip("Window", false) { send(InspectorCommand.SwitchView) }
			}

			LazyColumn(Modifier.fillMaxWidth().weight(1f).background(Inset)) {
				val rows = state.snapshot.rows
				items(rows.size) { index ->
					val row = rows.getOrNull(index) ?: return@items
					Box(
						Modifier.fillMaxWidth()
							.background(if (index == state.snapshot.selected) Accent else 0)
							.clickable(playClickSound = false) { send(InspectorCommand.Select(row.id)) }
							.padding(left = 2 + row.depth.coerceAtMost(12) * 5, top = 1, right = 0, bottom = 1)
					) {
						Text(row.label, shadow = false, softWrap = false, maxLines = 1)
					}
				}
			}

			ScrollableColumn(Modifier.fillMaxWidth().weight(1f)) {
				if (shown.details.isEmpty()) {
					Text("Hover a node. Click pins it, scroll or Alt goes to its parent.", shadow = false)
				}
				if (shown.canOpenSource) Chip("Open in IDE", false) { send(InspectorCommand.OpenSource) }
				if (shown.message.isNotEmpty()) Text(shown.message, shadow = false)
				for (line in shown.details) Text(line, shadow = false)
				for (line in shown.timings) Text(line, shadow = false)
			}
		}
	}
}

@Composable
private fun UiScope.Chip(label: String, on: Boolean, onClick: () -> Unit) {
	Box(
		Modifier.background(if (on) Accent else Idle)
			.clickable(onClick = onClick)
			.padding(horizontal = 3, vertical = 2)
	) {
		Text(label, shadow = false, softWrap = false)
	}
}
