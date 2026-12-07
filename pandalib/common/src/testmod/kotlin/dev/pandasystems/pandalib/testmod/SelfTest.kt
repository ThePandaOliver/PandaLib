package dev.pandasystems.pandalib.testmod

import com.mojang.blaze3d.platform.InputConstants
import dev.pandasystems.pandalib.testmod.ui.UiShowcaseState
import dev.pandasystems.pandalib.testmod.ui.createUiShowcaseScreen
import dev.pandasystems.pandalib.ui.hotreload.HotReload
import dev.pandasystems.pandalib.ui.input.FocusModifier
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorScreen
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.surface.ComposableScreen
import net.minecraft.client.KeyboardHandler
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.BackupConfirmScreen
import net.minecraft.network.chat.Component
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo

/**
 * Drives the showcase in a running client and logs what it finds, so a change can be checked without clicking through
 * the game by hand. Enabled by `-Dpandalib.testmod.selftest`; the client quits when it is done.
 *
 * `./gradlew :pandalib-fabric:runTestmodClient -PselfTest`
 *
 * With `runClientHotReload -PselfTest` it instead keeps the showcase open and takes a screenshot after every reload,
 * until a file called `selftest-stop` appears in the game directory.
 */
object SelfTest {
	val enabled = System.getProperty("pandalib.testmod.selftest") != null

	private var ticks = 0
	private var readyTicks = 0
	private var step = 0
	private var wait = 0
	private var failures = 0
	private var screen: ComposableScreen? = null
	private val hotReload = System.getProperty("pandalib.testmod.selftest") == "hotreload"
	private var generation = 0
	private var shots = 0

	private fun log(message: String) = println("[selftest] $message")

	private fun check(name: String, ok: Boolean) {
		if (!ok) failures++
		log("${if (ok) "PASS" else "FAIL"} $name")
	}

	fun tick(state: UiShowcaseState) {
		if (!enabled) return
		val mc = Minecraft.getInstance()
		ticks++
		if (!mc.isGameLoadFinished || mc.gui.overlay() != null) return
		// The world is a throwaway copy that another loader may have saved last, so join it without a backup.
		if (step == 0 && mc.gui.screen() is BackupConfirmScreen) skipBackup(mc.gui.screen() as BackupConfirmScreen)
		// Prefer to run inside a world, where the HUD exists; give up on the world after a minute.
		val inWorld = mc.level != null && mc.player != null
		if (step == 0 && (!inWorld || mc.gui.screen() != null) && ++readyTicks < 1200) return
		if (wait > 0) {
			wait--
			return
		}
		try {
			if (hotReload) watchReloads(mc, state) else advance(mc, state)
		} catch (t: Throwable) {
			check("self-test step $step threw $t", false)
			t.printStackTrace()
			finish(mc)
		}
	}

	private fun advance(mc: Minecraft, state: UiShowcaseState) {
		when (step++) {
			0 -> {
				log("starting after $ticks ticks, inWorld=${mc.level != null}, screen=${mc.gui.screen()?.javaClass?.name}")
				screen = createUiShowcaseScreen(state).also { mc.setScreenAndShow(it) }
				wait = 40
			}
			1 -> {
				val root = screen?.compositionHost?.rootNode
				check("showcase composed", root != null && root.children.isNotEmpty())
				check("showcase laid out", root != null && root.width > 0 && root.height > 0)
				screenshot(mc, "showcase")
				wait = 10
			}
			2 -> {
				val button = screen!!.compositionHost!!.rootNode.firstFocusable()
				check("found the button", button != null)
				if (button != null) click(button)
				wait = 10
			}
			3 -> {
				check("clicking the button reached the state (count=${state.count})", state.count == 1)
				state.showHud = true
				state.sliderValue = 0.8f
				wait = 20
			}
			4 -> {
				screenshot(mc, "showcase-changed")
				wait = 10
			}
			5 -> {
				mc.gui.setScreen(null)
				wait = 20
			}
			6 -> {
				check("screen disposed its composition", screen!!.compositionHost == null)
				if (mc.level != null) screenshot(mc, "hud")
				wait = 20
			}
			7 -> {
				screen = createUiShowcaseScreen(state).also { mc.setScreenAndShow(it) }
				wait = 20
			}
			8 -> {
				pressKey(mc, InputConstants.KEY_F8)
				check("the toggle key opens the inspector", InspectorOverlay.isOpen)
				wait = 10
			}
			9 -> {
				pinButton()
				wait = 20
			}
			10 -> {
				val selected = InspectorOverlay.model.selected
				val source = selected?.let(InspectorOverlay.model::sourceOf)
				check("inspector click pinned a node", selected != null)
				check("the node maps to the showcase source ($source)", source?.fileName == "UiShowcaseScreen.kt")
				check("the click did not reach the UI (count=${state.count})", state.count == 1)
				screenshot(mc, "inspector")
				wait = 10
			}
			11 -> {
				InspectorOverlay.session.settings.showBoundaries = true
				InspectorOverlay.session.settings.composableTree = true
				InspectorOverlay.model.selectParent()
				wait = 20
			}
			12 -> {
				screenshot(mc, "inspector-boxes")
				wait = 10
			}
			13 -> {
				InspectorOverlay.setOpen(false)
				mc.gui.setScreen(null)
				wait = 10
			}
			14 -> {
				if (mc.level != null) {
					InspectorOverlay.setOpen(true)
					check("inspecting the HUD opens a screen to free the mouse", mc.gui.screen() is InspectorScreen)
				}
				wait = 20
			}
			15 -> {
				if (mc.level != null) {
					check("the HUD is inspectable", InspectorOverlay.model.allNodes().any())
					screenshot(mc, "inspector-hud")
				}
				wait = 10
			}
			16 -> {
				InspectorOverlay.setOpen(false)
				check("closing the inspector closes its screen", mc.gui.screen() == null)
				wait = 10
			}
			else -> finish(mc)
		}
	}

	/** Presses a key the way the window does, so that the inspector's Mixin is what receives it. */
	private fun pressKey(mc: Minecraft, key: Int) {
		val keyPress = KeyboardHandler::class.java.getDeclaredMethod(
			"keyPress", Long::class.javaPrimitiveType, Int::class.javaPrimitiveType, KeyEvent::class.java
		)
		keyPress.isAccessible = true
		keyPress.invoke(mc.keyboardHandler, 0L, 1, KeyEvent(key, 0, 0))
	}

	/** Clicks the middle of the showcase's button with the inspector open. */
	private fun pinButton() {
		val bounds = screen!!.compositionHost!!.rootNode.firstFocusable()!!.boundsInRoot
		val x = bounds.left + bounds.width / 2.0
		val y = bounds.top + bounds.height / 2.0
		InspectorOverlay.click(x, y, 0, true)
		InspectorOverlay.click(x, y, 0, false)
	}

	private fun watchReloads(mc: Minecraft, state: UiShowcaseState) {
		if (step == 0) {
			step = 1
			state.count = 7
			state.showHud = true
			screen = createUiShowcaseScreen(state).also { mc.setScreenAndShow(it) }
			wait = 40
			return
		}
		if (shots == 0 && !InspectorOverlay.isOpen) {
			// With a node pinned, to see that it stays selected across reloads
			InspectorOverlay.setOpen(true)
			wait = 10
			shots = -1
			return
		}
		if (shots == -1 && InspectorOverlay.model.selected == null) {
			pinButton()
			wait = 10
			shots = 0
			return
		}
		if (shots == 0 || generation != HotReload.generation) {
			if (shots > 0 && generation != HotReload.generation) {
				generation = HotReload.generation
				// Give the new composition and the toast time to appear
				wait = 30
				shots = -shots
				return
			}
		}
		if (shots <= 0) {
			shots = -shots + 1
			log("generation $generation composed=${screen?.compositionHost != null} count=${state.count} selected=${InspectorOverlay.model.selected?.let(InspectorOverlay.model::sourceOf)}")
			screenshot(mc, "reload-$generation")
		}
		if (mc.gameDirectory.resolve("selftest-stop").delete()) finish(mc)
	}

	private fun skipBackup(screen: BackupConfirmScreen) {
		val skip = Component.translatable("selectWorld.backupJoinSkipButton").string
		val button = screen.children().filterIsInstance<AbstractWidget>().firstOrNull { it.message.string == skip } ?: return
		log("joining without a backup")
		val event = MouseButtonEvent(button.x + 1.0, button.y + 1.0, MouseButtonInfo(0, 0))
		screen.mouseClicked(event, false)
		screen.mouseReleased(event)
	}

	private fun finish(mc: Minecraft) {
		log("done, $failures failure(s)")
		step = Int.MAX_VALUE
		wait = Int.MAX_VALUE
		mc.stop()
	}

	private fun screenshot(mc: Minecraft, name: String) {
		Screenshot.grab(mc.gameDirectory, "selftest-$name.png", mc.gameRenderer.mainRenderTarget(), 1) { log("screenshot $name") }
	}

	private fun UiNode.firstFocusable(): UiNode? =
		if (modifier.any { it is FocusModifier }) this else children.firstNotNullOfOrNull { it.firstFocusable() }

	private fun click(node: UiNode) {
		val bounds = node.boundsInRoot
		val event = MouseButtonEvent(bounds.left + bounds.width / 2.0, bounds.top + bounds.height / 2.0, MouseButtonInfo(0, 0))
		screen!!.mouseClicked(event, false)
		screen!!.mouseReleased(event)
	}
}
