package dev.pandasystems.pandalib.ui.inspector.overlay

import com.mojang.blaze3d.platform.InputConstants
import dev.pandasystems.pandalib.core.platform.MinecraftRuntime
import dev.pandasystems.pandalib.ui.dsl.ManagedComposition
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.inspector.swing.AwtBootstrap
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.inspector.swing.GameWindow
import dev.pandasystems.pandalib.ui.inspector.swing.GameWindowState
import dev.pandasystems.pandalib.ui.inspector.swing.InspectorPreferences
import dev.pandasystems.pandalib.ui.inspector.swing.InspectorWindow
import dev.pandasystems.pandalib.ui.inspector.swing.Shortcuts
import dev.pandasystems.pandalib.ui.inspector.swing.ViewRequest
import dev.pandasystems.pandalib.ui.inspector.swing.awtKeyCode
import dev.pandasystems.pandalib.ui.inspector.swing.usesWindow
import dev.pandasystems.pandalib.ui.minecraft.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.minecraft.MinecraftUi
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseClicked
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseDragged
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseReleased
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.drawErrorOverlay
import dev.pandasystems.pandalib.ui.render.renderUiTree
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import org.slf4j.LoggerFactory
import java.awt.GraphicsEnvironment
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

/** Frees the mouse while inspecting the HUD, where no screen is open. Draws nothing of its own. */
class InspectorScreen : Screen(Component.literal("UI inspector")) {
	override fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {}

	override fun isPauseScreen(): Boolean = false
}

/**
 * The in-game UI inspector. Only works in a development environment.
 *
 * The toggle key opens it (F8 unless changed). Hovering highlights a node, clicking pins it, the scroll wheel or Alt
 * walks to its parent, and Escape unpins and then closes. The highlights are drawn in the game. The tree and properties
 * are in a window beside the game's, or in a panel inside it; F9 switches.
 *
 * `-Dpandalib.inspector.view=auto|swing|ingame` chooses the view and `-Dpandalib.inspector.mode=docked|detached` how
 * the window starts.
 */
object InspectorOverlay {
	val toggleKey: KeyMapping =
		KeyMapping("key.pandalib_ui_inspector.toggle", InputConstants.KEY_F8, KeyMapping.Category.DEBUG)
	val switchViewKey: KeyMapping =
		KeyMapping("key.pandalib_ui_inspector.switch_view", InputConstants.KEY_F9, KeyMapping.Category.DEBUG)

	val model: InspectorModel = InspectorModel()
	val session: InspectorSession = InspectorSession(model)

	/** What the in-game panel shows. */
	val panel: PanelState = PanelState()

	var isOpen: Boolean = false
		private set

	/** The node under the mouse. */
	var hovered: UiNode? = null
		private set

	private val logger = LoggerFactory.getLogger("PandaLib UI inspector")
	private var installed = false
	private var panelWidth = 160
	private var pressedInPanel: Int? = null
	private var lastMouse = 0.0 to 0.0

	/** From the views, which may be on another thread. */
	private val commands = ConcurrentLinkedQueue<InspectorCommand>()

	private var request = ViewRequest.parse(System.getProperty("pandalib.inspector.view"))

	/** Why there can be no window, once that is known. */
	@Volatile
	private var awtFailure: String? = null
	private var awtChecked = false

	@Volatile
	private var window: InspectorWindow? = null
	private var showingWindow = false
	private var sentState: GameWindowState? = null
	private var sentSnapshot: InspectorSnapshot? = null
	private var snapshotAt = 0L
	private var autoIconifyBefore: Boolean? = null

	private val dispatcher = InputDispatcher()
	private val composition = ManagedComposition(
		MinecraftUi.content { InspectorPanel(panel, panelWidth) { commands.add(it) } },
		inspectable = false
	) { dispatcher.reset() }

	/** Called by the loader modules when the client starts, before any UI exists. */
	fun install() {
		if (installed || !MinecraftRuntime.isDevelopmentEnvironment) return
		installed = true
		InspectorHooks.current = model
	}

	fun setOpen(open: Boolean) {
		if (!installed || open == isOpen) return
		isOpen = open
		model.recording = open
		val minecraft = Minecraft.getInstance()
		if (open) {
			session.message = ""
			if (minecraft.gui.screen() == null) minecraft.gui.setScreen(InspectorScreen())
			updateView()
		} else {
			showWindow(false)
			commands.clear()
			model.select(null)
			hovered = null
			pressedInPanel = null
			composition.dispose()
			if (minecraft.gui.screen() is InspectorScreen) minecraft.gui.setScreen(null)
		}
	}

	/** Called once for every turn of the game's loop, whether or not anything is drawn. */
	fun tick() {
		if (!isOpen) return
		while (isOpen) execute(commands.poll() ?: break)
		if (isOpen) updateView()
	}

	/** Whether the inspector's window has the keyboard, which then counts as the game having it. */
	fun holdsFocus(): Boolean = isOpen && window?.hasFocus == true

	/** Called when the game closes. */
	fun shutdown() {
		window?.close()
	}

	private fun execute(command: InspectorCommand) {
		if (session.execute(command)) return
		when (command) {
			InspectorCommand.OpenSource -> openSource()
			InspectorCommand.Escape -> if (model.selected != null) model.select(null) else setOpen(false)
			InspectorCommand.Close -> setOpen(false)
			InspectorCommand.SwitchView -> switchView()
			else -> {}
		}
	}

	private fun switchView() {
		session.message = ""
		if (showingWindow) {
			request = ViewRequest.INGAME
		} else if (!AwtBootstrap.isMac() && awtAvailable()) {
			request = ViewRequest.SWING
		} else {
			session.message = "No window here: ${awtFailure ?: "not supported on macOS"}"
		}
		updateView()
	}

	private fun awtAvailable(): Boolean {
		if (!awtChecked) {
			awtChecked = true
			try {
				if (GraphicsEnvironment.isHeadless()) windowFailed("AWT is headless")
			} catch (e: Throwable) {
				windowFailed(e.toString())
			}
		}
		return awtFailure == null
	}

	/** From any thread. The game goes on with the in-game panel. */
	private fun windowFailed(reason: String) {
		if (awtFailure != null) return
		awtFailure = reason
		logger.warn("The inspector's window is not available, using the in-game panel: {}", reason)
	}

	/** Chooses between the window and the panel, and keeps the window informed of the game's. */
	private fun updateView() {
		val mac = AwtBootstrap.isMac()
		val possible = !mac && request != ViewRequest.INGAME && awtAvailable()
		val handle = Minecraft.getInstance().window.handle()
		val state = if (possible) readGameWindow(handle) else null
		val wanted = state != null &&
			usesWindow(request, mac, awtFailure == null, state.exclusiveFullscreen, state.monitors.size)
		if (wanted != showingWindow) showWindow(wanted)
		if (state == null || !wanted) return

		keepFullscreenVisible(handle, state.exclusiveFullscreen)
		follow(state)
	}

	/** Called from GLFW when the game window moves or resizes, which on Windows happens while no frames are run. */
	fun gameWindowChanged() {
		if (!isOpen || !showingWindow) return
		readGameWindow(Minecraft.getInstance().window.handle())?.let(::follow)
	}

	private fun readGameWindow(handle: Long): GameWindowState? = try {
		GameWindow.read(handle)
	} catch (e: Throwable) {
		windowFailed(e.toString())
		null
	}

	private fun follow(state: GameWindowState) {
		if (state == sentState) return
		sentState = state
		window?.follow(state)
	}

	private fun showWindow(show: Boolean) {
		showingWindow = show
		sentState = null
		sentSnapshot = null
		snapshotAt = 0
		pressedInPanel = null
		if (show) {
			composition.dispose()
			val open = window ?: newWindow().also { window = it }
			open.open(Shortcuts(awtKeyCode(toggleKey.saveString()), awtKeyCode(switchViewKey.saveString())))
		} else {
			window?.close()
			keepFullscreenVisible(Minecraft.getInstance().window.handle(), false)
		}
	}

	private fun newWindow(): InspectorWindow {
		val file = File(Minecraft.getInstance().gameDirectory, "config/pandalib-inspector.properties")
		val preferences = InspectorPreferences(file)
		preferences.load(System.getProperty("pandalib.inspector.mode"))
		return InspectorWindow(preferences, send = { commands.add(it) }, onFailure = { windowFailed(it.toString()) })
	}

	private fun keepFullscreenVisible(handle: Long, needed: Boolean) {
		val before = autoIconifyBefore
		if (needed && before == null) {
			autoIconifyBefore = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY) == GLFW.GLFW_TRUE
			GameWindow.setAutoIconify(handle, false)
		} else if (!needed && before != null) {
			autoIconifyBefore = null
			GameWindow.setAutoIconify(handle, before)
		}
	}

	/** Called after the game's GUI is drawn, every frame. */
	fun render(graphics: GuiGraphicsExtractor) {
		if (!installed) return
		model.endFrame()
		if (!isOpen) return
		val minecraft = Minecraft.getInstance()
		if (minecraft.gui.screen() == null) {
			setOpen(false)
			return
		}

		val width = graphics.guiWidth()
		val height = graphics.guiHeight()
		panelWidth = (width * 2 / 5).coerceIn(120, 200)
		val (x, y) = mouse()
		// With the window in use the mouse is often elsewhere, where its last position means nothing
		val away = showingWindow &&
			GLFW.glfwGetWindowAttrib(minecraft.window.handle(), GLFW.GLFW_HOVERED) != GLFW.GLFW_TRUE
		hovered = if (away || isOverPanel(x)) null else model.pick(x, y)

		graphics.nextStratum()
		val drawScope = MinecraftDrawScope(graphics, minecraft.font)
		if (session.settings.showBoundaries) model.roots.forEach { drawScope.drawBoundaries(it) }
		if (session.settings.showFlashes) drawFlashes(drawScope)
		model.recentlyReloaded().forEach { drawScope.drawOutline(it.visualBoundsInRoot, 0xFFFFA020.toInt()) }
		hovered?.takeIf { it !== model.selected }?.let { drawScope.drawBoxModel(it) }
		model.selected?.let { drawScope.drawBoxModel(it, 0xFFFFE040.toInt()) }

		if (showingWindow) {
			sendSnapshot()
		} else {
			drawPanel(graphics, drawScope, width, height, x, y)
		}
		lastMouse = x to y
	}

	/** At most ten times a second, and only when something differs. */
	private fun sendSnapshot() {
		val now = System.nanoTime()
		if (now - snapshotAt < 100_000_000L) return
		snapshotAt = now
		val snapshot = session.snapshot(hovered)
		if (snapshot == sentSnapshot) return
		sentSnapshot = snapshot
		window?.show(snapshot)
	}

	private fun drawPanel(
		graphics: GuiGraphicsExtractor, drawScope: MinecraftDrawScope, width: Int, height: Int, x: Double, y: Double
	) {
		panel.snapshot = session.snapshot(hovered)
		graphics.nextStratum()
		composition.use { host ->
			host.layout(width, height)
			dispatcher.updateHover(host.rootNode, x, y)
			val button = pressedInPanel
			val (lastX, lastY) = lastMouse
			if (button != null && (lastX != x || lastY != y)) {
				dispatcher.dispatchMouseDragged(mouseEvent(x, y, button), x - lastX, y - lastY)
			}
			renderUiTree(host.rootNode, drawScope)
		}
		composition.error?.let { drawScope.drawErrorOverlay(it, width, height) }
	}

	private fun drawFlashes(drawScope: MinecraftDrawScope) {
		val now = System.nanoTime()
		val duration = 600_000_000L
		for (node in model.allNodes()) {
			val age = now - (model.statsOf(node).changedAt ?: continue)
			if (age >= duration) continue
			val alpha = (0x90 * (duration - age) / duration).toInt()
			val bounds = node.visualBoundsInRoot
			drawScope.fillRect(bounds.left, bounds.top, bounds.width, bounds.height, (alpha shl 24) or 0xFFD000)
		}
	}

	private fun openSource() {
		val source = model.selected?.let(model::sourceOf) ?: return
		session.message = "Opening $source"
		Thread({
			val result = SourceNavigation.open(source)
			Minecraft.getInstance().execute { session.message = result }
		}, "PandaLib inspector: open source").apply { isDaemon = true }.start()
	}

	private fun mouse(): Pair<Double, Double> {
		val minecraft = Minecraft.getInstance()
		return minecraft.mouseHandler.getScaledXPos(minecraft.window) to minecraft.mouseHandler.getScaledYPos(minecraft.window)
	}

	private fun isOverPanel(x: Double): Boolean = !showingWindow &&
		if (panel.onLeft) x < panelWidth else x >= Minecraft.getInstance().window.guiScaledWidth - panelWidth

	private fun mouseEvent(x: Double, y: Double, button: Int) = MouseButtonEvent(x, y, MouseButtonInfo(button, 0))

	/** Returns whether the inspector used the click, so that the game must not. */
	fun onMouseButton(button: Int, pressed: Boolean): Boolean {
		if (!isOpen) return false
		val (x, y) = mouse()
		click(x, y, button, pressed)
		return true
	}

	/** A click at a point in GUI coordinates, while open. */
	fun click(x: Double, y: Double, button: Int, pressed: Boolean) {
		val event = mouseEvent(x, y, button)
		if (pressed) {
			if (isOverPanel(x)) {
				pressedInPanel = button
				lastMouse = x to y
				composition.ifPresent { dispatcher.dispatchMouseClicked(it.rootNode, event, false) }
			} else if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				session.message = ""
				model.select(model.pick(x, y))
			}
		} else if (pressedInPanel == button) {
			pressedInPanel = null
			composition.ifPresent { dispatcher.dispatchMouseReleased(it.rootNode, event) }
		}
	}

	fun onMouseScroll(deltaX: Double, deltaY: Double): Boolean {
		if (!isOpen) return false
		val (x, y) = mouse()
		if (isOverPanel(x)) {
			composition.ifPresent { dispatcher.dispatchMouseScrolled(it.rootNode, x, y, deltaX, deltaY) }
		} else if (deltaY > 0) {
			model.selectParent(hovered)
		} else if (deltaY < 0) {
			model.selectChild()
		}
		return true
	}

	/** For key presses. Returns whether the inspector used the key. */
	fun onKeyPress(event: KeyEvent): Boolean {
		if (!installed) return false
		if (toggleKey.matches(event)) {
			setOpen(!isOpen)
			return true
		}
		if (!isOpen) return false
		if (switchViewKey.matches(event)) {
			commands.add(InspectorCommand.SwitchView)
			return true
		}
		return when (event.key()) {
			InputConstants.KEY_LALT -> {
				model.selectParent(hovered)
				true
			}

			InputConstants.KEY_ESCAPE -> {
				execute(InspectorCommand.Escape)
				true
			}

			else -> false
		}
	}
}
