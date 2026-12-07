package dev.pandasystems.pandalib.ui.inspector.swing

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Where the docked window goes. Everything here is in the physical pixels GLFW uses, where monitors never overlap
 * whatever their scaling is, and converted to AWT's coordinates only at the end. No AWT, GLFW or game code.
 */

data class Rect(val x: Int, val y: Int, val width: Int, val height: Int) {
	val right: Int get() = x + width
	val bottom: Int get() = y + height
	val area: Long get() = width.toLong() * height

	operator fun contains(other: Rect): Boolean =
		other.x >= x && other.y >= y && other.right <= right && other.bottom <= bottom

	fun overlap(other: Rect): Long =
		max(0, min(right, other.right) - max(x, other.x)).toLong() * max(0, min(bottom, other.bottom) - max(y, other.y))
}

data class Insets(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

/** A screen as AWT describes it: bounds and insets in its scaled coordinates. */
data class AwtScreen(val bounds: Rect, val scale: Double, val insets: Insets = Insets())

/**
 * A monitor: where it is in physical pixels, what of it is free of task bars, and how AWT's coordinates relate.
 * [userX] and [userY] are AWT's coordinates of its corner.
 */
data class Monitor(val bounds: Rect, val usable: Rect, val scale: Double, val userX: Int, val userY: Int) {
	fun toUser(rect: Rect): Rect = Rect(
		userX + ((rect.x - bounds.x) / scale).roundToInt(),
		userY + ((rect.y - bounds.y) / scale).roundToInt(),
		(rect.width / scale).roundToInt(),
		(rect.height / scale).roundToInt()
	)

	fun toPhysical(rect: Rect): Rect = Rect(
		bounds.x + ((rect.x - userX) * scale).roundToInt(),
		bounds.y + ((rect.y - userY) * scale).roundToInt(),
		(rect.width * scale).roundToInt(),
		(rect.height * scale).roundToInt()
	)

	/** Logical pixels as physical ones on this monitor. */
	fun scaled(logical: Int): Int = (logical * scale).roundToInt()
}

/**
 * Pairs AWT's screens with the monitors GLFW reports in [physical]. The two do not number them alike, so they are
 * matched by size and then by position.
 */
fun matchMonitors(physical: List<Rect>, screens: List<AwtScreen>): List<Monitor> {
	val free = physical.toMutableList()
	return screens.map { screen ->
		val width = (screen.bounds.width * screen.scale).roundToInt()
		val height = (screen.bounds.height * screen.scale).roundToInt()
		// AWT keeps the physical origin on some systems and scales it on others
		fun distance(rect: Rect): Int = min(
			abs(rect.x - screen.bounds.x) + abs(rect.y - screen.bounds.y),
			abs(rect.x - (screen.bounds.x * screen.scale).roundToInt()) +
				abs(rect.y - (screen.bounds.y * screen.scale).roundToInt())
		)

		val bounds = free.filter { abs(it.width - width) <= 2 && abs(it.height - height) <= 2 }.minByOrNull(::distance)
			?: Rect(screen.bounds.x, screen.bounds.y, width, height)
		free.remove(bounds)
		fun inset(value: Int) = (value * screen.scale).roundToInt()
		val insets = screen.insets
		val usable = Rect(
			bounds.x + inset(insets.left),
			bounds.y + inset(insets.top),
			bounds.width - inset(insets.left) - inset(insets.right),
			bounds.height - inset(insets.top) - inset(insets.bottom)
		)
		Monitor(bounds, usable, screen.scale, screen.bounds.x, screen.bounds.y)
	}
}

/** The monitor most of [rect] is on. */
fun List<Monitor>.monitorOf(rect: Rect): Monitor? = maxByOrNull { it.bounds.overlap(rect) }

enum class Spot { RIGHT, LEFT, BELOW, ABOVE, ELSEWHERE, OVERLAY }

/** The sides of the game window that can be chosen, in the order they are tried. */
val SIDES: List<Spot> = listOf(Spot.RIGHT, Spot.LEFT, Spot.BELOW, Spot.ABOVE)

data class Placement(val spot: Spot, val bounds: Rect, val monitor: Monitor)

/** The smallest window still worth having, in logical pixels. */
private const val MIN_WIDTH = 280
private const val MIN_HEIGHT = 240

/**
 * Places a window [logicalWidth] wide next to [game], the game window's visible frame. In order: on the [preferred]
 * side, the other [SIDES], the largest free area of any monitor, and last over the game's right edge, or its left edge
 * if that side is preferred. Where it was before does not matter, so it returns to [preferred] once there is room.
 *
 * A side has room if the whole window would be on screen there, even when that is across two monitors.
 */
fun place(game: Rect, monitors: List<Monitor>, logicalWidth: Int, preferred: Spot = Spot.RIGHT): Placement? {
	val own = monitors.monitorOf(game) ?: return null

	for (spot in listOf(preferred) + (SIDES - preferred)) {
		val bounds = when (spot) {
			Spot.RIGHT, Spot.LEFT -> beside(spot, game, own, monitors, logicalWidth)
			else -> belowOrAbove(spot, game, monitors)
		} ?: continue
		return Placement(spot, bounds, monitors.monitorOf(bounds) ?: own)
	}

	var best: Pair<Rect, Monitor>? = null
	for (monitor in monitors) {
		for (area in freeAreas(monitor.usable, game)) {
			if (area.width < monitor.scaled(MIN_WIDTH) || area.height < monitor.scaled(MIN_HEIGHT)) continue
			if (best == null || area.area > best.first.area) best = area to monitor
		}
	}
	best?.let { (area, monitor) ->
		val width = min(monitor.scaled(logicalWidth), area.width)
		val height = min(max(game.height, monitor.scaled(MIN_HEIGHT)), area.height)
		// Against the edge nearest to the game
		val x = if (area.x >= game.x) area.x else area.right - width
		val y = game.y.coerceIn(area.y, area.bottom - height)
		return Placement(Spot.ELSEWHERE, Rect(x, y, width, height), monitor)
	}

	val width = min(own.scaled(logicalWidth), own.usable.width)
	val height = min(game.height, own.usable.height)
	val edge = if (preferred == Spot.LEFT) game.x else game.right - width
	val x = edge.coerceIn(own.usable.x, own.usable.right - width)
	val y = game.y.coerceIn(own.usable.y, own.usable.bottom - height)
	return Placement(Spot.OVERLAY, Rect(x, y, width, height), own)
}

/** Whether every part of [rect] is on some monitor's usable area. Monitors do not overlap, so the parts add up. */
private fun List<Monitor>.covers(rect: Rect): Boolean = sumOf { it.usable.overlap(rect) } == rect.area

/** Right or left of the game: top aligned and as high, moved or shortened only as far as the screens require. */
private fun beside(spot: Spot, game: Rect, own: Monitor, monitors: List<Monitor>, logicalWidth: Int): Rect? {
	fun at(width: Int) = Rect(if (spot == Spot.RIGHT) game.right else game.x - width, game.y, width, game.height)
	// The width is in the pixels of the monitor the window ends up on, which may be the neighbour of the game's
	val first = at(own.scaled(logicalWidth))
	val host = monitors.filter { it.usable.overlap(first) > 0 }.maxByOrNull { it.usable.overlap(first) } ?: return null
	val ideal = at(host.scaled(logicalWidth))
	if (monitors.covers(ideal)) return ideal

	val touched = monitors.filter { it.usable.overlap(ideal) > 0 }
	if (touched.isEmpty()) return null
	val top = touched.maxOf { it.usable.y }
	val bottom = touched.minOf { it.usable.bottom }
	val height = min(game.height, bottom - top)
	if (height < min(game.height, host.scaled(MIN_HEIGHT))) return null
	return Rect(ideal.x, game.y.coerceIn(top, bottom - height), ideal.width, height).takeIf { monitors.covers(it) }
}

/** Below or above the game and as wide, on whichever monitors are there. */
private fun belowOrAbove(spot: Spot, game: Rect, monitors: List<Monitor>): Rect? {
	val edge = if (spot == Spot.BELOW) game.bottom else game.y
	// The first row of pixels past the game says which monitors the window would be on
	fun row(x: Int, width: Int) = Rect(x, if (spot == Spot.BELOW) edge else edge - 1, width, 1)

	fun fit(x: Int, width: Int): Rect? {
		val touched = monitors.filter { it.usable.overlap(row(x, width)) > 0 }
		if (touched.isEmpty()) return null
		val room = if (spot == Spot.BELOW) touched.minOf { it.usable.bottom } - edge
		else edge - touched.maxOf { it.usable.y }
		val height = min(game.height, room)
		val scale = touched.maxBy { it.usable.overlap(row(x, width)) }
		if (height < scale.scaled(MIN_HEIGHT) || width < scale.scaled(MIN_WIDTH)) return null
		return Rect(x, if (spot == Spot.BELOW) edge else edge - height, width, height).takeIf { monitors.covers(it) }
	}

	fit(game.x, game.width)?.let { return it }
	// Part of that is off screen: keep to the monitor most of the game's edge is on
	val host = monitors.filter { it.usable.overlap(row(game.x, game.width)) > 0 }
		.maxByOrNull { it.usable.overlap(row(game.x, game.width)) } ?: return null
	val width = min(game.width, host.usable.width)
	return fit(game.x.coerceIn(host.usable.x, host.usable.right - width), width)
}

/** The strips of [usable] on each side of [game]. All of it when the game is on another monitor. */
private fun freeAreas(usable: Rect, game: Rect): List<Rect> {
	if (usable.overlap(game) == 0L) return listOf(usable)
	return listOf(
		Rect(game.right, usable.y, usable.right - game.right, usable.height),
		Rect(usable.x, usable.y, game.x - usable.x, usable.height),
		Rect(usable.x, game.bottom, usable.width, usable.bottom - game.bottom),
		Rect(usable.x, usable.y, usable.width, game.y - usable.y)
	).filter { it.width > 0 && it.height > 0 }
}
