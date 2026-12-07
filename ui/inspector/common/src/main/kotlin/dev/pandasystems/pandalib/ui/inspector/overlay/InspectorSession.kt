package dev.pandasystems.pandalib.ui.inspector.overlay

import dev.pandasystems.pandalib.ui.animation.UiTimeControls
import dev.pandasystems.pandalib.ui.hotreload.HotReload
import dev.pandasystems.pandalib.ui.node.UiNode
import java.util.WeakHashMap

/** The inspector's switches, shared by its views and by the highlights drawn in the game. */
class InspectorSettings {
	var showBoundaries: Boolean = false
	var showFlashes: Boolean = false

	/** The tree of composable calls rather than of nodes. */
	var composableTree: Boolean = false
}

/** A line of the tree. [id] stands for the node, which a view on another thread must not hold. */
data class SnapshotRow(val id: Int, val depth: Int, val label: String)

/** Everything a view shows, as plain values. Safe to hand to any thread. */
data class InspectorSnapshot(
	val rows: List<SnapshotRow> = emptyList(),
	/** The index of the selected line in [rows], or -1. */
	val selected: Int = -1,
	val details: List<String> = emptyList(),
	val canOpenSource: Boolean = false,
	val message: String = "",
	val showBoundaries: Boolean = false,
	val showFlashes: Boolean = false,
	val composableTree: Boolean = false,
	val paused: Boolean = false,
	val slow: Boolean = false,
	/** The latest hot reloads, newest first. */
	val timings: List<String> = emptyList()
)

/** What a view asks for. Sent from any thread, carried out on the render thread. */
sealed interface InspectorCommand {
	data class Select(val id: Int) : InspectorCommand
	data object SelectParent : InspectorCommand
	data object SelectChild : InspectorCommand
	data class ShowBoundaries(val on: Boolean) : InspectorCommand
	data class ShowFlashes(val on: Boolean) : InspectorCommand
	data class ComposableTree(val on: Boolean) : InspectorCommand
	data class Pause(val on: Boolean) : InspectorCommand
	data object Step : InspectorCommand
	data class SlowMotion(val on: Boolean) : InspectorCommand
	data object OpenSource : InspectorCommand

	/** Unpins, and closes when nothing is pinned. */
	data object Escape : InspectorCommand
	data object Close : InspectorCommand

	/** Between the in-game panel and the window. */
	data object SwitchView : InspectorCommand
}

private const val KEPT_TIMINGS = 5

/**
 * The model behind the views: it turns the inspector's state into [InspectorSnapshot]s and carries out the commands that
 * need nothing from the platform. Render thread only.
 */
class InspectorSession(val model: InspectorModel, val settings: InspectorSettings = InspectorSettings()) {
	var message: String = ""

	private val ids = WeakHashMap<UiNode, Int>()
	private var nextId = 0
	private var shown: Map<Int, UiNode> = emptyMap()
	private var seenReport: String? = null
	private val timings = ArrayDeque<String>()

	fun snapshot(hovered: UiNode?): InspectorSnapshot {
		val rows = if (settings.composableTree) composableRows(model) else nodeRows(model)
		val nodes = HashMap<Int, UiNode>()
		var selected = -1
		val lines = rows.mapIndexed { index, row ->
			// Several calls can stand for one node; each line still needs its own id
			var id = row.node?.let { node -> ids.getOrPut(node) { nextId++ } } ?: -1
			if (id in nodes) id = -(index + 2)
			row.node?.let { nodes[id] = it }
			if (row.selected && selected < 0) selected = index
			SnapshotRow(id, row.depth, row.label)
		}
		shown = nodes

		val report = HotReload.lastReport
		if (report !== seenReport && report != null) {
			timings.addFirst(report)
			while (timings.size > KEPT_TIMINGS) timings.removeLast()
		}
		seenReport = report

		val described = model.selected ?: hovered
		return InspectorSnapshot(
			rows = lines,
			selected = selected,
			details = described?.let { details(model, it) } ?: emptyList(),
			canOpenSource = model.selected?.let(model::sourceOf) != null,
			message = message,
			showBoundaries = settings.showBoundaries,
			showFlashes = settings.showFlashes,
			composableTree = settings.composableTree,
			paused = UiTimeControls.paused,
			slow = UiTimeControls.speed < 1f,
			timings = timings.toList()
		)
	}

	/** Carries out [command] if it only concerns the model, and returns whether it did. */
	fun execute(command: InspectorCommand): Boolean {
		when (command) {
			is InspectorCommand.Select -> {
				val node = shown[command.id]?.takeIf { it.isAttached } ?: return true
				message = ""
				model.select(node)
			}

			InspectorCommand.SelectParent -> model.selectParent()
			InspectorCommand.SelectChild -> model.selectChild()
			is InspectorCommand.ShowBoundaries -> settings.showBoundaries = command.on
			is InspectorCommand.ShowFlashes -> settings.showFlashes = command.on
			is InspectorCommand.ComposableTree -> settings.composableTree = command.on
			is InspectorCommand.Pause -> UiTimeControls.paused = command.on
			InspectorCommand.Step -> UiTimeControls.step()
			is InspectorCommand.SlowMotion -> UiTimeControls.speed = if (command.on) 0.2f else 1f
			InspectorCommand.OpenSource, InspectorCommand.Escape, InspectorCommand.Close, InspectorCommand.SwitchView ->
				return false
		}
		return true
	}
}
