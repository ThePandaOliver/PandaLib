package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.interactive.Button
import dev.pandasystems.pandalib.ui.components.interactive.Checkbox
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.HotReloadStatus
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import dev.pandasystems.pandalib.ui.input.FocusManager
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.border
import dev.pandasystems.pandalib.ui.modifier.fillMaxWidth
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.width
import dev.pandasystems.pandalib.ui.render.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.render.renderUiTree
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.surface.MinecraftMainDispatcher
import dev.pandasystems.pandalib.ui.surface.UiReloadRegistry
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.ui.unit.Constraints

/**
 * The popup behind the dev indicator. It is built with PandaLib UI itself, in its own composition that is only
 * alive while the menu is open. Any failure just closes the menu.
 */
internal class DevMenu {
	private val focus = FocusManager()
	private val dispatcher = InputDispatcher(focus)
	private var host: CompositionHost? = null

	private var left = 0
	private var top = 0

	val isOpen: Boolean get() = host != null

	fun open() {
		if (host != null) return
		host = CompositionHost(coroutineContext = MinecraftMainDispatcher) { MenuContent(onClose = ::close) }
	}

	fun close() {
		runCatching { host?.dispose() }
		host = null
		focus.clearFocus()
	}

	/** Positions the menu next to the indicator at ([ix], [iy]) so it opens toward the screen centre. */
	fun layout(ix: Int, iy: Int, indicatorSize: Int, screenWidth: Int, screenHeight: Int) {
		val h = host ?: return
		h.layout(Constraints(maxWidth = screenWidth, maxHeight = screenHeight))
		val w = h.rootNode.width
		val hgt = h.rootNode.height
		val x = if (ix + indicatorSize / 2 < screenWidth / 2) ix else ix + indicatorSize - w
		val y = if (iy + indicatorSize / 2 < screenHeight / 2) iy + indicatorSize + 4 else iy - hgt - 4
		left = x.coerceIn(0, (screenWidth - w).coerceAtLeast(0))
		top = y.coerceIn(0, (screenHeight - hgt).coerceAtLeast(0))
	}

	fun render(draw: MinecraftDrawScope, mouseX: Int, mouseY: Int) {
		val h = host ?: return
		dispatcher.updateHover(h.rootNode, mouseX - left.toDouble(), mouseY - top.toDouble())
		draw.translate(left.toFloat(), top.toFloat()) { renderUiTree(h.rootNode, draw) }
	}

	fun contains(x: Double, y: Double): Boolean {
		val h = host ?: return false
		return x >= left && x < left + h.rootNode.width && y >= top && y < top + h.rootNode.height
	}

	fun press(x: Double, y: Double, button: Int, doubleClick: Boolean, modifiers: Int): Boolean {
		val h = host ?: return false
		return dispatcher.dispatchPress(h.rootNode, PointerEvent.Press(x - left, y - top, button, doubleClick, modifiers))
	}

	fun release(x: Double, y: Double, button: Int, modifiers: Int): Boolean {
		val h = host ?: return false
		return dispatcher.dispatchRelease(h.rootNode, PointerEvent.Release(x - left, y - top, button, modifiers))
	}

	private companion object {
		const val WIDTH = 170
	}

	private fun UiScope.MenuContent(onClose: () -> Unit) {
		var autoReload by remember { mutableStateOf(DevState.autoReload) }
		val error = HotReloadStatus.lastError

		Column(
			modifier = Modifier
				.width(WIDTH)
				.background(PandaTheme.Colors.Surface)
				.border(1, PandaTheme.Colors.SurfaceBorder)
				.padding(6),
			verticalArrangement = Arrangement.spacedBy(3)
		) {
			Text("PandaLib UI dev", color = PandaTheme.Colors.TextSecondary)
			Button("Recompile all", onClick = { HotReloadUi.reloadNow() }, modifier = Modifier.fillMaxWidth())
			Button(
				"Restart UI (keep state)",
				onClick = { UiReloadRegistry.restartAll(keepState = true); onClose() },
				modifier = Modifier.fillMaxWidth()
			)
			Button(
				"Reset UI state",
				onClick = { UiReloadRegistry.restartAll(keepState = false); onClose() },
				modifier = Modifier.fillMaxWidth()
			)
			Checkbox(
				checked = DevState.inspect,
				onCheckedChange = { DevState.toggleInspect(it); if (it) onClose() },
				label = "Inspect element"
			)
			Checkbox(
				checked = DevState.showBounds,
				onCheckedChange = { DevState.toggleShowBounds(it) },
				label = "Layout bounds"
			)
			Checkbox(
				checked = autoReload,
				onCheckedChange = { autoReload = it; DevState.autoReload = it },
				label = "Auto-reload"
			)
			if (error != null) {
				Text("Last error", color = 0xFFFCA5A5.toInt())
				Text(
					"${error::class.simpleName}: ${error.message ?: ""}",
					color = PandaTheme.Colors.TextSecondary,
					maxLines = 3
				)
				val frame = firstUserFrame(error)
				if (frame != null) {
					Button("Open ${frame.file}:${frame.line}", onClick = { IdeBridge.open(frame) }, modifier = Modifier.fillMaxWidth())
				}
				Button(
					"Copy error",
					onClick = { IdeBridge.copyToClipboard(error.stackTraceToString()) },
					modifier = Modifier.fillMaxWidth()
				)
			}
		}
	}
}
