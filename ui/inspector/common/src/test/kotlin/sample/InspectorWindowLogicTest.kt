// The parts of the inspector's window that need neither a screen nor the game.
package sample

import dev.pandasystems.pandalib.ui.inspector.swing.AwtScreen
import dev.pandasystems.pandalib.ui.inspector.swing.InspectorPreferences
import dev.pandasystems.pandalib.ui.inspector.swing.Insets
import dev.pandasystems.pandalib.ui.inspector.swing.Monitor
import dev.pandasystems.pandalib.ui.inspector.swing.Rect
import dev.pandasystems.pandalib.ui.inspector.swing.Spot
import dev.pandasystems.pandalib.ui.inspector.swing.ViewRequest
import dev.pandasystems.pandalib.ui.inspector.swing.awtKeyCode
import dev.pandasystems.pandalib.ui.inspector.swing.isReachable
import dev.pandasystems.pandalib.ui.inspector.swing.matchMonitors
import dev.pandasystems.pandalib.ui.inspector.swing.place
import dev.pandasystems.pandalib.ui.inspector.swing.usesWindow
import java.awt.event.KeyEvent
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InspectorWindowLogicTest {
	/** 1920x1080 with a 40 pixel task bar. */
	private val main = Monitor(Rect(0, 0, 1920, 1080), Rect(0, 0, 1920, 1040), 1.0, 0, 0)
	private val second = Monitor(Rect(1920, 0, 1920, 1080), Rect(1920, 0, 1920, 1080), 1.0, 1920, 0)

	@Test
	fun `the window goes right of the game, top aligned and as high`() {
		val placed = place(Rect(100, 100, 900, 600), listOf(main), 380)!!
		assertEquals(Spot.RIGHT, placed.spot)
		assertEquals(Rect(1000, 100, 380, 600), placed.bounds)
	}

	@Test
	fun `without room on the preferred side it goes to another, and returns when there is room`() {
		val atRightEdge = Rect(1000, 100, 900, 600)
		val placed = place(atRightEdge, listOf(main), 380)!!
		assertEquals(Spot.LEFT, placed.spot)
		assertEquals(Rect(620, 100, 380, 600), placed.bounds)

		val middle = Rect(500, 100, 900, 600)
		assertEquals(Spot.RIGHT, place(middle, listOf(main), 380)!!.spot)
		assertEquals(Spot.LEFT, place(middle, listOf(main), 380, Spot.LEFT)!!.spot)
		assertEquals(Spot.RIGHT, place(Rect(100, 100, 900, 600), listOf(main), 380, Spot.LEFT)!!.spot)
	}

	@Test
	fun `then below and above`() {
		val below = place(Rect(0, 0, 1920, 600), listOf(main), 380)!!
		assertEquals(Spot.BELOW, below.spot)
		assertEquals(Rect(0, 600, 1920, 440), below.bounds)

		val above = place(Rect(0, 440, 1920, 600), listOf(main), 380)!!
		assertEquals(Spot.ABOVE, above.spot)
		assertEquals(Rect(0, 0, 1920, 440), above.bounds)
	}

	@Test
	fun `a side may reach across onto the next monitor`() {
		val placed = place(Rect(800, 100, 900, 600), listOf(main, second), 380)!!
		assertEquals(Spot.RIGHT, placed.spot)
		assertEquals(Rect(1700, 100, 380, 600), placed.bounds)
	}

	@Test
	fun `below and above stay on the monitor the game is on`() {
		val game = Rect(2200, 300, 900, 400)

		val below = place(game, listOf(main, second), 380, Spot.BELOW)!!
		assertEquals(Rect(2200, 700, 900, 380), below.bounds)
		assertEquals(second, below.monitor)

		val above = place(game, listOf(main, second), 380, Spot.ABOVE)!!
		assertEquals(Rect(2200, 0, 900, 300), above.bounds)
		assertEquals(second, above.monitor)
	}

	@Test
	fun `a game filling its monitor sends the window to another, or lies under it`() {
		val maximized = Rect(0, 0, 1920, 1040)

		val elsewhere = place(maximized, listOf(main, second), 380)!!
		assertTrue(elsewhere.bounds in second.usable, elsewhere.toString())
		assertEquals(1920, elsewhere.bounds.x)

		val overlay = place(maximized, listOf(main), 380)!!
		assertEquals(Spot.OVERLAY, overlay.spot)
		assertEquals(Rect(1540, 0, 380, 1040), overlay.bounds)
	}

	@Test
	fun `widths are logical pixels of the monitor the window is on`() {
		val scaled = Monitor(Rect(0, 0, 2560, 1440), Rect(0, 0, 2560, 1380), 1.5, 0, 0)
		val placed = place(Rect(150, 150, 1200, 900), listOf(scaled), 380)!!
		assertEquals(Rect(1350, 150, 570, 900), placed.bounds)
		assertEquals(Rect(900, 100, 380, 600), placed.monitor.toUser(placed.bounds))
		assertEquals(placed.bounds, scaled.toPhysical(scaled.toUser(placed.bounds)))
	}

	@Test
	fun `screens are matched to monitors by size and position, with their task bars`() {
		val physical = listOf(Rect(2560, 0, 1920, 1080), Rect(0, 0, 2560, 1440))
		val screens = listOf(
			AwtScreen(Rect(0, 0, 1707, 960), 1.5, Insets(bottom = 40)),
			AwtScreen(Rect(2560, 0, 1920, 1080), 1.0)
		)
		val monitors = matchMonitors(physical, screens)

		assertEquals(Rect(0, 0, 2560, 1440), monitors[0].bounds)
		assertEquals(Rect(0, 0, 2560, 1380), monitors[0].usable)
		assertEquals(Rect(2560, 0, 1920, 1080), monitors[1].bounds)
		assertEquals(Rect(2660, 10, 100, 100), monitors[1].toUser(Rect(2660, 10, 100, 100)))
	}

	@Test
	fun `the view follows the request and what the system allows`() {
		fun window(request: ViewRequest, mac: Boolean = false, awt: Boolean = true, full: Boolean = false, monitors: Int = 1) =
			usesWindow(request, mac, awt, full, monitors)

		assertTrue(window(ViewRequest.AUTO))
		assertFalse(window(ViewRequest.INGAME))
		assertFalse(window(ViewRequest.SWING, mac = true))
		assertFalse(window(ViewRequest.SWING, awt = false))
		assertFalse(window(ViewRequest.AUTO, full = true))
		assertTrue(window(ViewRequest.AUTO, full = true, monitors = 2))
		assertTrue(window(ViewRequest.SWING, full = true))
		assertEquals(ViewRequest.INGAME, ViewRequest.parse("InGame"))
		assertEquals(ViewRequest.AUTO, ViewRequest.parse(null))
		assertEquals(ViewRequest.AUTO, ViewRequest.parse("nonsense"))
	}

	@Test
	fun `key names become AWT codes`() {
		assertEquals(KeyEvent.VK_F8, awtKeyCode("key.keyboard.f8"))
		assertEquals(KeyEvent.VK_F13, awtKeyCode("key.keyboard.f13"))
		assertEquals(KeyEvent.VK_I, awtKeyCode("key.keyboard.i"))
		assertEquals(KeyEvent.VK_F, awtKeyCode("key.keyboard.f"))
		assertNull(awtKeyCode("key.mouse.4"))
		assertNull(awtKeyCode("key.keyboard.unknown"))
	}

	@Test
	fun `preferences survive a restart, and the mode can be forced`() {
		val directory = Files.createTempDirectory("preferences").toFile()
		val file = directory.resolve("config/inspector.properties")
		try {
			InspectorPreferences(file).apply {
				detached = true
				width = 420
			side = Spot.BELOW
				detachedBounds = Rect(10, 20, 400, 700)
				save()
			}
			val loaded = InspectorPreferences(file).apply { load() }
			assertEquals(listOf(true, 420, Rect(10, 20, 400, 700)), listOf(loaded.detached, loaded.width, loaded.detachedBounds))
			assertEquals(Spot.BELOW, loaded.side)
			assertFalse(InspectorPreferences(file).apply { load("docked") }.detached)

			val screens = listOf(Rect(0, 0, 1920, 1080))
			assertTrue(isReachable(Rect(10, 20, 400, 700), screens))
			assertFalse(isReachable(Rect(2500, 20, 400, 700), screens))
			assertFalse(isReachable(Rect(10, -500, 400, 700), screens))
		} finally {
			directory.deleteRecursively()
		}
	}
}
