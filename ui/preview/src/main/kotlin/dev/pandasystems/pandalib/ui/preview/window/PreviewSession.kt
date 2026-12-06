package dev.pandasystems.pandalib.ui.preview.window

import com.mojang.blaze3d.platform.cursor.CursorType
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.preview.UiPreview
import dev.pandasystems.pandalib.ui.dev.DevComposition
import dev.pandasystems.pandalib.ui.dev.UiDevApi
import dev.pandasystems.pandalib.ui.input.FocusManager
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.node.UiNode
import java.awt.AlphaComposite
import java.awt.image.BufferedImage
import java.lang.reflect.InvocationTargetException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.relativeTo
import kotlin.io.path.walk

/** A function marked [UiPreview]. */
internal data class PreviewTarget(val label: String, val className: String, val method: String, val width: Int, val height: Int) {
	override fun toString() = label
}

/** Finds the [UiPreview] functions in the compiled classes of the whitelisted packages. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
internal fun findPreviews(loader: ClassLoader, roots: List<Path>, packages: List<String>): List<PreviewTarget> {
	val names = LinkedHashSet<String>()
	for (root in roots.filter { Files.isDirectory(it) }) {
		root.walk().filter { it.extension == "class" }.forEach { file ->
			val name = file.relativeTo(root).toString().removeSuffix(".class").replace(java.io.File.separatorChar, '.')
			if ('$' !in name && UiDevApi.includesClass(packages, name)) names.add(name)
		}
	}
	return names.flatMap { name ->
		val type = runCatching { Class.forName(name, false, loader) }.getOrNull() ?: return@flatMap emptyList()
		runCatching { type.declaredMethods.toList() }.getOrDefault(emptyList()).mapNotNull { method ->
			val preview = method.getAnnotation(UiPreview::class.java) ?: return@mapNotNull null
			if (!java.lang.reflect.Modifier.isStatic(method.modifiers) || method.parameterCount != 1 || method.parameterTypes[0] != UiScope::class.java) return@mapNotNull null
			PreviewTarget(preview.name.ifBlank { method.name }, name, method.name, preview.width, preview.height)
		}
	}.sortedBy { it.label.lowercase() }
}

/** The preview's UI: a composition of one [PreviewTarget], its input state, and the picture it is drawn into. */
internal class PreviewSession(var loader: ClassLoader) {
	val focus = FocusManager()
	val dispatcher = InputDispatcher(focus)

	var width = 480
	var height = 270
	var target: PreviewTarget? = null
		private set

	/** The latest picture, at one pixel per GUI pixel. */
	var image: BufferedImage = Java2DDrawScope.newImage(width, height)
		private set
	var cursor: CursorType? = null
		private set

	private var composition = newComposition()
	val host: CompositionHost? get() = composition.current
	val root: UiNode? get() = host?.rootNode

	private fun newComposition(): DevComposition = UiDevApi.createComposition { invokeTarget(this) }

	private fun invokeTarget(scope: UiScope) {
		val current = target ?: return
		val type = Class.forName(current.className, true, loader)
		val method = type.declaredMethods.first { it.name == current.method && it.parameterCount == 1 }.apply { isAccessible = true }
		try {
			method.invoke(null, scope)
		} catch (e: InvocationTargetException) {
			throw e.targetException ?: e
		}
	}

	fun select(next: PreviewTarget?) {
		composition.dispose()
		focus.clearFocus()
		target = next
		composition = newComposition()
	}

	/** Rebuilds the composition from the newest code. [keepState] carries remembered values over. */
	fun restart(keepState: Boolean) {
		focus.clearFocus()
		composition.restart(keepState)
	}

	fun dispose() = composition.dispose()

	/** Lays out and draws one frame. [pointer] is where the pointer is in GUI pixels, or null if it is not over the UI. */
	fun render(pointer: Pair<Double, Double>?) {
		if (image.width != width || image.height != height) image = Java2DDrawScope.newImage(width, height)
		val activeHost = composition.layout(width, height)
		dispatcher.updateHover(activeHost.rootNode, pointer?.first ?: -1.0, pointer?.second ?: -1.0)

		val g = image.createGraphics()
		try {
			g.composite = AlphaComposite.Clear
			g.fillRect(0, 0, width, height)
			g.composite = AlphaComposite.SrcOver
			val scope = Java2DDrawScope(g)
			UiDevApi.render(activeHost.rootNode, scope)
			val tooltip = dispatcher.activeTooltipLines ?: scope.pendingTooltip
			if (pointer != null && !tooltip.isNullOrEmpty()) {
				scope.drawTooltip(tooltip, pointer.first.toInt(), pointer.second.toInt(), width, height)
			}
			cursor = dispatcher.activeCursorType ?: scope.requestedCursor
		} finally {
			g.dispose()
		}
	}

	// --- Simulated input: act on a node as if the pointer were over its middle ---

	fun center(node: UiNode): Pair<Double, Double> {
		val bounds = node.boundsInRoot
		return (bounds.left + bounds.width / 2.0) to (bounds.top + bounds.height / 2.0)
	}

	fun press(at: Pair<Double, Double>, button: Int = MouseButtons.LEFT) {
		val root = root ?: return
		dispatcher.updateHover(root, at.first, at.second)
		dispatcher.dispatchPress(root, PointerEvent.Press(at.first, at.second, button))
	}

	fun release(at: Pair<Double, Double>, button: Int = MouseButtons.LEFT) {
		val root = root ?: return
		dispatcher.dispatchRelease(root, PointerEvent.Release(at.first, at.second, button))
	}
}
