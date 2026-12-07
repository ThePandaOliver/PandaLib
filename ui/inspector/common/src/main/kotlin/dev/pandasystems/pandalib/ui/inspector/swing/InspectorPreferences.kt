package dev.pandasystems.pandalib.ui.inspector.swing

import java.io.File
import java.util.Properties

const val DEFAULT_WIDTH: Int = 380

/**
 * What the window remembers between sessions, in [file]. [width] is the docked width in logical pixels, [side] the side
 * of the game it docks on when there is room, and [detachedBounds] are in AWT's coordinates.
 */
class InspectorPreferences(private val file: File) {
	var detached: Boolean = false
	var width: Int = DEFAULT_WIDTH
	var side: Spot = Spot.RIGHT
	var detachedBounds: Rect? = null

	/** Reads the file, then applies [mode], which is `docked`, `detached` or null for what was saved. */
	fun load(mode: String? = null) {
		val saved = Properties()
		if (file.isFile) runCatching { file.reader().use(saved::load) }
		detached = saved.getProperty("mode") == "detached"
		width = saved.getProperty("width")?.toIntOrNull()?.coerceIn(200, 2000) ?: DEFAULT_WIDTH
		side = SIDES.firstOrNull { it.name.equals(saved.getProperty("side"), ignoreCase = true) } ?: Spot.RIGHT
		val bounds = listOf("x", "y", "width", "height").map { saved.getProperty("detached.$it")?.toIntOrNull() }
		detachedBounds = if (bounds.any { it == null }) null else Rect(bounds[0]!!, bounds[1]!!, bounds[2]!!, bounds[3]!!)
		when (mode?.lowercase()) {
			"docked" -> detached = false
			"detached" -> detached = true
		}
	}

	fun save() {
		val saved = Properties()
		saved.setProperty("mode", if (detached) "detached" else "docked")
		saved.setProperty("width", width.toString())
		saved.setProperty("side", side.name.lowercase())
		detachedBounds?.let {
			saved.setProperty("detached.x", it.x.toString())
			saved.setProperty("detached.y", it.y.toString())
			saved.setProperty("detached.width", it.width.toString())
			saved.setProperty("detached.height", it.height.toString())
		}
		runCatching {
			file.parentFile?.mkdirs()
			file.writer().use { saved.store(it, "PandaLib UI inspector window (development only)") }
		}
	}
}

/** Whether enough of a saved window is on a screen to be grabbed and moved. */
fun isReachable(window: Rect, screens: List<Rect>): Boolean {
	val titleBar = Rect(window.x, window.y, window.width, 30)
	return screens.any { it.overlap(titleBar) >= 100 * 20 }
}
