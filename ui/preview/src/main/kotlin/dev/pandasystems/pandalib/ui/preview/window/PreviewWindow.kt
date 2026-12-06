package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.render.UiCursor
import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.dev.UiDevTools
import dev.pandasystems.pandalib.ui.preview.engine.IdeBridge
import dev.pandasystems.pandalib.ui.input.CharInputEvent
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.input.KeyModifiers
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.node.UiNode
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.io.File
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.BorderFactory
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTextArea
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.event.TreeSelectionListener
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

/** What the window needs from whoever runs it: reload controls and the files it may open in the IDE. */
internal interface PreviewHost {
	val sourceDirs: List<Path>
	fun reloadAll()
}

/**
 * The preview window: the UI drawn at a chosen size and zoom, with controls for time (pause, step, slow motion),
 * a layout inspector, and simulated input.
 */
internal class PreviewWindow(private val session: PreviewSession, private val host: PreviewHost) {
	private val frame = JFrame("PandaLib UI Preview")
	private val canvas = Canvas()

	private val targetBox = JComboBox<PreviewTarget>()
	private val sizeBox = JComboBox(arrayOf("From preview", "427 x 240", "480 x 270", "640 x 360", "854 x 480", "960 x 540", "1280 x 720"))
	private val zoomBox = JComboBox(arrayOf("1x", "2x", "3x", "4x"))
	private val backgroundBox = JComboBox(arrayOf("Dark", "Light", "Checker", "Game green"))
	private val interactBox = JCheckBox("Interact", true)
	private val boundsBox = JCheckBox("Layout bounds")
	private val pauseButton = JButton("Pause")
	private val speedBox = JComboBox(arrayOf("0.1x", "0.25x", "0.5x", "1x", "2x"))
	private val timeLabel = JLabel("t = 0.00 s")
	private val statusLabel = JLabel(" ")
	private val problem = JTextArea().apply { isEditable = false; foreground = Color(0xFFB4B4); rows = 3; font = Font(Font.MONOSPACED, Font.PLAIN, 12) }
	private val problemPane = JScrollPane(problem).apply { isVisible = false }

	private val tree = JTree(DefaultTreeModel(DefaultMutableTreeNode("(nothing yet)")))
	private val details = JTextArea().apply { isEditable = false; font = Font(Font.MONOSPACED, Font.PLAIN, 12) }

	private var paused = false
	private var stepRequested = false
	private var needsRender = true
	private var virtualNanos = System.nanoTime()
	private var originNanos = virtualNanos
	private var lastTick = System.nanoTime()
	private var pointer: Pair<Double, Double>? = null
	private var heldPointer: Pair<Double, Double>? = null
	private var hoverNode: UiNode? = null
	private var selected: UiNode? = null
	private var treeSignature = 0
	private var updatingTree = false
	private var lastDrag: Pair<Double, Double>? = null

	private val zoom get() = zoomBox.selectedIndex + 1
	private val speed get() = speedBox.selectedItem.toString().removeSuffix("x").toDouble()
	private val inspecting get() = !interactBox.isSelected

	fun show(targets: List<PreviewTarget>, initial: PreviewTarget?) {
		build(targets, initial)
		frame.isVisible = true
		Timer(16) { tick() }.start()
	}

	/** Creates the window without showing it. */
	internal fun build(targets: List<PreviewTarget>, initial: PreviewTarget?) {
		setTargets(targets, initial)
		buildFrame()
		applyTarget()
	}

	/** Draws one frame and returns a picture of the whole window, for tests. */
	internal fun snapshot(): java.awt.image.BufferedImage {
		tick()
		frame.doLayout()
		frame.validate()
		val image = java.awt.image.BufferedImage(frame.width, frame.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
		image.createGraphics().also { frame.rootPane.setSize(frame.width, frame.height); frame.rootPane.doLayout(); frame.rootPane.paint(it); it.dispose() }
		return image
	}

	/** Updates the list of previews after a reload, keeping the one that is open. */
	fun setTargets(targets: List<PreviewTarget>, keep: PreviewTarget? = session.target) {
		val chosen = targets.firstOrNull { keep != null && it.className == keep.className && it.method == keep.method } ?: targets.firstOrNull()
		val listeners = targetBox.actionListeners
		listeners.forEach(targetBox::removeActionListener)
		targetBox.model = DefaultComboBoxModel(targets.toTypedArray())
		targetBox.selectedItem = chosen
		listeners.forEach(targetBox::addActionListener)
		if (chosen != session.target) session.select(chosen)
		needsRender = true
	}

	/** Called after a reload: [error] is shown instead of the usual status when set. */
	fun reloaded(error: Throwable?) {
		if (error == null) {
			session.restart(keepState = true)
			statusLabel.text = "Reloaded ${java.time.LocalTime.now().withNano(0)}"
			statusLabel.foreground = Color(0x2E7D32)
			problemPane.isVisible = false
		} else {
			statusLabel.text = "Reload failed, showing the last working UI"
			statusLabel.foreground = Color(0xC62828)
			problem.text = error.message.orEmpty()
			problem.caretPosition = 0
			problemPane.isVisible = true
		}
		frame.revalidate()
		needsRender = true
	}

	fun reloading() {
		statusLabel.text = "Compiling..."
		statusLabel.foreground = Color(0x1565C0)
	}

	// --- Frame ---

	private fun buildFrame() {
		frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
		val top = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
			add(targetBox); add(sizeBox); add(zoomBox); add(backgroundBox)
			add(JButton("Reload all").apply { addActionListener { host.reloadAll() } })
			add(JButton("Restart").apply { toolTipText = "Rebuild from scratch: state and animations start over"; addActionListener { restartFromScratch() } })
			add(JButton("Screenshot").apply { addActionListener { screenshot() } })
		}
		val bottom = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
			add(interactBox); add(boundsBox)
			add(pauseButton)
			add(JButton("Step").apply { toolTipText = "Advance animations by one frame"; addActionListener { if (!paused) togglePause(); stepRequested = true } })
			add(JLabel("Speed")); add(speedBox)
			add(timeLabel)
			add(statusLabel)
		}
		speedBox.selectedItem = "1x"
		zoomBox.selectedItem = "2x"
		sizeBox.selectedItem = "From preview"

		val side = JPanel(BorderLayout()).apply {
			val tools = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
				add(JButton("Hover").apply { toolTipText = "Hold the pointer over the selected element"; addActionListener { simulate { heldPointer = session.center(it) } } })
				add(JButton("Press").apply { addActionListener { simulate { heldPointer = session.center(it); session.press(heldPointer!!) } } })
				add(JButton("Release").apply { addActionListener { simulate { session.release(session.center(it)) } } })
				add(JButton("Click").apply { addActionListener { simulate { val at = session.center(it); heldPointer = at; session.press(at); session.release(at) } } })
				add(JButton("Let go").apply { toolTipText = "Stop holding the pointer"; addActionListener { heldPointer = null; needsRender = true } })
				add(JButton("Open in IDE").apply { addActionListener { openSelected() } })
			}
			add(tools, BorderLayout.NORTH)
			add(JSplitPane(JSplitPane.VERTICAL_SPLIT, JScrollPane(tree), JScrollPane(details)).apply { resizeWeight = 0.65 }, BorderLayout.CENTER)
			preferredSize = Dimension(340, 400)
		}

		frame.layout = BorderLayout()
		frame.add(top, BorderLayout.NORTH)
		frame.add(JSplitPane(JSplitPane.HORIZONTAL_SPLIT, JScrollPane(canvas), side).apply { resizeWeight = 1.0 }, BorderLayout.CENTER)
		frame.add(JPanel(BorderLayout()).apply { add(problemPane, BorderLayout.CENTER); add(bottom, BorderLayout.SOUTH) }, BorderLayout.SOUTH)

		targetBox.addActionListener { session.select(targetBox.selectedItem as? PreviewTarget); applyTarget() }
		sizeBox.addActionListener { applyTarget() }
		zoomBox.addActionListener { applyTarget() }
		backgroundBox.addActionListener { canvas.repaint() }
		boundsBox.addActionListener { canvas.repaint() }
		interactBox.addActionListener { hoverNode = null; heldPointer = null; needsRender = true }
		pauseButton.addActionListener { togglePause() }
		tree.addTreeSelectionListener(TreeSelectionListener {
			if (!updatingTree) { selected = (tree.lastSelectedPathComponent as? DefaultMutableTreeNode)?.userObject.let { (it as? Entry)?.node }; describe(); canvas.repaint() }
		})
		frame.pack()
		frame.setSize(1280, 760)
		frame.setLocationRelativeTo(null)
	}

	private fun togglePause() {
		paused = !paused
		pauseButton.text = if (paused) "Play" else "Pause"
	}

	private fun restartFromScratch() {
		session.restart(keepState = false)
		originNanos = virtualNanos
		needsRender = true
	}

	private fun applyTarget() {
		val preview = session.target
		val chosen = sizeBox.selectedItem.toString()
		if (chosen == "From preview" || chosen.isBlank()) {
			session.width = preview?.width?.takeIf { it > 0 } ?: 480
			session.height = preview?.height?.takeIf { it > 0 } ?: 270
		} else {
			val (w, h) = chosen.split("x").map { it.trim().toInt() }
			session.width = w; session.height = h
		}
		canvas.preferredSize = Dimension(session.width * zoom, session.height * zoom)
		canvas.revalidate()
		needsRender = true
	}

	// --- Time and drawing ---

	private fun tick() {
		val now = System.nanoTime()
		val elapsed = now - lastTick
		lastTick = now
		var render = needsRender
		if (!paused) {
			virtualNanos += (elapsed * speed).toLong()
			UiFrameClock.advanceFrame(virtualNanos)
			render = true
		} else if (stepRequested) {
			virtualNanos += 16_666_667L
			UiFrameClock.advanceFrame(virtualNanos)
			render = true
		}
		stepRequested = false
		if (render) {
			needsRender = false
			runCatching { session.render(if (inspecting && heldPointer == null) null else heldPointer ?: pointer) }
				.onFailure { statusLabel.text = "Render failed: ${it.message}" }
			canvas.cursor = when (session.cursor) {
				UiCursor.PointingHand -> Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
				UiCursor.IBeam -> Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR)
				else -> Cursor.getDefaultCursor()
			}
			timeLabel.text = "t = %.2f s".format((virtualNanos - originNanos) / 1e9)
			refreshTreeIfChanged()
			canvas.repaint()
		}
	}

	private fun screenshot() {
		val chooser = JFileChooser().apply { selectedFile = File("ui-preview.png") }
		if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return
		val z = zoom
		val scaled = java.awt.image.BufferedImage(session.image.width * z, session.image.height * z, java.awt.image.BufferedImage.TYPE_INT_ARGB)
		scaled.createGraphics().apply { drawImage(session.image, 0, 0, scaled.width, scaled.height, null); dispose() }
		ImageIO.write(scaled, "png", chooser.selectedFile)
		runCatching {
			java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(object : Transferable {
				override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
				override fun isDataFlavorSupported(flavor: DataFlavor?) = flavor == DataFlavor.imageFlavor
				override fun getTransferData(flavor: DataFlavor?): Any = scaled
			}, null)
		}
		statusLabel.text = "Saved ${chooser.selectedFile.name} (also copied)"
	}

	// --- Inspector ---

	private class Entry(val node: UiNode, val label: String) {
		override fun toString() = label
	}

	private fun nameOf(node: UiNode): String = UiDevTools.nameOf(node)

	private fun allNodes(): List<UiNode> {
		val out = ArrayList<UiNode>()
		fun walk(node: UiNode) { out.add(node); node.children.forEach(::walk) }
		session.root?.let(::walk)
		return out
	}

	private fun refreshTreeIfChanged() {
		val nodes = allNodes()
		val signature = nodes.fold(nodes.size) { acc, node -> acc * 31 + System.identityHashCode(node) }
		if (signature == treeSignature) return
		treeSignature = signature
		updatingTree = true
		try {
			var toSelect: DefaultMutableTreeNode? = null
			fun build(node: UiNode): DefaultMutableTreeNode {
				val b = node.boundsInParent
				val source = UiDevTools.sourceLocations(node).firstOrNull()?.let { "  ${it.file}:${it.line}" }.orEmpty()
				val item = DefaultMutableTreeNode(Entry(node, "${nameOf(node)}  ${b.width}x${b.height}$source"))
				if (node === selected) toSelect = item
				node.children.forEach { item.add(build(it)) }
				return item
			}
			val rootItem = session.root?.let(::build) ?: DefaultMutableTreeNode("(nothing yet)")
			tree.model = DefaultTreeModel(rootItem)
			var row = 0
			while (row < tree.rowCount && row < 300) tree.expandRow(row++)
			toSelect?.let { tree.selectionPath = TreePath(it.path) }
			if (toSelect == null) selected = null
		} finally {
			updatingTree = false
		}
		describe()
	}

	private fun describe() {
		val node = selected
		details.text = if (node == null) "Click an element while Interact is off, or pick one in the tree." else buildString {
			val b = node.boundsInRoot
			appendLine(nameOf(node))
			appendLine("position  ${b.left}, ${b.top}")
			appendLine("size      ${b.width} x ${b.height}")
			appendLine("children  ${node.children.size}")
			appendLine()
			appendLine("modifiers")
			node.modifier.foldIn(Unit) { _, element -> appendLine("  $element") }
			appendLine()
			appendLine("created at")
			UiDevTools.sourceLocations(node).ifEmpty { null }?.forEach { appendLine("  ${it.file}:${it.line}  ${it.method}") } ?: appendLine("  (unknown)")
		}
		details.caretPosition = 0
	}

	private fun openSelected() {
		val frame = selected?.let { UiDevTools.sourceLocations(it).firstOrNull() } ?: return
		IdeBridge.open(frame, host.sourceDirs)
	}

	private fun simulate(action: (UiNode) -> Unit) {
		val node = selected ?: return
		action(node)
		needsRender = true
	}

	private fun nodeAt(x: Double, y: Double): UiNode? =
		allNodes().lastOrNull { it.boundsInRoot.contains(x, y) }

	// --- Canvas ---

	private inner class Canvas : JPanel() {
		init {
			isFocusable = true
			setFocusTraversalKeysEnabled(false)
			val mouse = object : MouseAdapter() {
				override fun mouseMoved(e: MouseEvent) = moved(e)
				override fun mouseDragged(e: MouseEvent) = dragged(e)
				override fun mouseExited(e: MouseEvent) { pointer = null; hoverNode = null; needsRender = true }
				override fun mousePressed(e: MouseEvent) { requestFocusInWindow(); pressed(e) }
				override fun mouseReleased(e: MouseEvent) = released(e)
				override fun mouseWheelMoved(e: MouseWheelEvent) = scrolled(e)
			}
			addMouseListener(mouse); addMouseMotionListener(mouse); addMouseWheelListener(mouse)
			addKeyListener(object : KeyAdapter() {
				override fun keyPressed(e: KeyEvent) = key(e, true)
				override fun keyReleased(e: KeyEvent) = key(e, false)
				override fun keyTyped(e: KeyEvent) = typed(e)
			})
		}

		override fun paintComponent(g: Graphics) {
			super.paintComponent(g)
			val g2 = g as Graphics2D
			val z = zoom
			val w = session.width * z
			val h = session.height * z
			drawBackground(g2, w, h)
			g2.drawImage(session.image, 0, 0, w, h, null)
			if (boundsBox.isSelected) allNodes().forEach { outline(g2, it, Color(0x3D, 0xB8, 0xFF, 140), z) }
			hoverNode?.takeIf { inspecting }?.let { fill(g2, it, Color(0x3D, 0xB8, 0xFF, 70), z) }
			selected?.let { outline(g2, it, Color(0xFF, 0xA0, 0x00), z, 2) }
		}

		private fun drawBackground(g: Graphics2D, w: Int, h: Int) {
			when (backgroundBox.selectedItem) {
				"Light" -> { g.color = Color(0xE8E8E8); g.fillRect(0, 0, w, h) }
				"Game green" -> { g.color = Color(0x4C7F2F); g.fillRect(0, 0, w, h) }
				"Checker" -> for (y in 0 until h step 16) for (x in 0 until w step 16) {
					g.color = if ((x / 16 + y / 16) % 2 == 0) Color(0x666666) else Color(0x888888)
					g.fillRect(x, y, 16, 16)
				}
				else -> { g.color = Color(0x1E1E1E); g.fillRect(0, 0, w, h) }
			}
		}

		private fun outline(g: Graphics2D, node: UiNode, color: Color, z: Int, thickness: Int = 1) {
			val b = node.boundsInRoot
			g.color = color
			g.stroke = java.awt.BasicStroke(thickness.toFloat())
			g.drawRect(b.left * z, b.top * z, (b.width * z - 1).coerceAtLeast(0), (b.height * z - 1).coerceAtLeast(0))
		}

		private fun fill(g: Graphics2D, node: UiNode, color: Color, z: Int) {
			val b = node.boundsInRoot
			g.color = color
			g.fillRect(b.left * z, b.top * z, b.width * z, b.height * z)
		}
	}

	private fun gui(e: MouseEvent) = (e.x.toDouble() / zoom) to (e.y.toDouble() / zoom)

	private fun modifiers(e: java.awt.event.InputEvent) =
		(if (e.isShiftDown) KeyModifiers.SHIFT else 0) or (if (e.isControlDown) KeyModifiers.CONTROL else 0) or (if (e.isAltDown) KeyModifiers.ALT else 0)

	private fun button(e: MouseEvent) = when (e.button) {
		MouseEvent.BUTTON3 -> MouseButtons.RIGHT
		MouseEvent.BUTTON2 -> MouseButtons.MIDDLE
		else -> MouseButtons.LEFT
	}

	private fun moved(e: MouseEvent) {
		val at = gui(e)
		pointer = at
		if (inspecting) hoverNode = nodeAt(at.first, at.second)
		else session.root?.let { session.dispatcher.dispatchMouseMoved(it, at.first, at.second) }
		needsRender = true
		canvas.repaint()
	}

	private fun dragged(e: MouseEvent) {
		val at = gui(e)
		pointer = at
		val last = lastDrag ?: at
		lastDrag = at
		if (inspecting) { hoverNode = nodeAt(at.first, at.second); canvas.repaint(); return }
		session.dispatcher.dispatchDrag(PointerEvent.Drag(at.first, at.second, button(e), at.first - last.first, at.second - last.second, modifiers(e)))
		needsRender = true
	}

	private fun pressed(e: MouseEvent) {
		val at = gui(e)
		pointer = at
		lastDrag = at
		val root = session.root ?: return
		if (inspecting) {
			selected = nodeAt(at.first, at.second)
			treeSignature = 0
			if (e.clickCount > 1) openSelected()
		} else {
			session.dispatcher.dispatchPress(root, PointerEvent.Press(at.first, at.second, button(e), e.clickCount > 1, modifiers(e)))
		}
		needsRender = true
	}

	private fun released(e: MouseEvent) {
		lastDrag = null
		val root = session.root ?: return
		if (inspecting) return
		val at = gui(e)
		session.dispatcher.dispatchRelease(root, PointerEvent.Release(at.first, at.second, button(e), modifiers(e)))
		needsRender = true
	}

	private fun scrolled(e: MouseWheelEvent) {
		val root = session.root ?: return
		if (inspecting) return
		val at = gui(e)
		session.dispatcher.dispatchMouseScrolled(root, at.first, at.second, 0.0, -e.preciseWheelRotation)
		needsRender = true
	}

	private fun key(e: KeyEvent, down: Boolean) {
		if (inspecting) return
		val code = glfwKey(e.keyCode) ?: return
		val event = KeyInputEvent(code, 0, modifiers(e), down)
		val handled = session.focus.dispatchKeyEvent(event)
		if (down && !handled && event.isTab) session.root?.let { session.focus.moveFocus(it, forward = !event.hasShiftDown) }
		if (down && !handled && event.isEscape) session.focus.clearFocus()
		needsRender = true
	}

	private fun typed(e: KeyEvent) {
		if (inspecting || e.isControlDown || e.isAltDown || e.keyChar.code < 32 || e.keyChar.code == 127) return
		session.focus.dispatchCharEvent(CharInputEvent(e.keyChar.code))
		needsRender = true
	}

	/** AWT's key codes are GLFW's for letters, digits and punctuation; the rest are mapped by hand. */
	private fun glfwKey(code: Int): Int? = when (code) {
		KeyEvent.VK_ESCAPE -> 256
		KeyEvent.VK_ENTER -> 257
		KeyEvent.VK_TAB -> 258
		KeyEvent.VK_BACK_SPACE -> 259
		KeyEvent.VK_INSERT -> 260
		KeyEvent.VK_DELETE -> 261
		KeyEvent.VK_RIGHT -> 262
		KeyEvent.VK_LEFT -> 263
		KeyEvent.VK_DOWN -> 264
		KeyEvent.VK_UP -> 265
		KeyEvent.VK_PAGE_UP -> 266
		KeyEvent.VK_PAGE_DOWN -> 267
		KeyEvent.VK_HOME -> 268
		KeyEvent.VK_END -> 269
		in KeyEvent.VK_F1..KeyEvent.VK_F12 -> 290 + (code - KeyEvent.VK_F1)
		KeyEvent.VK_SHIFT, KeyEvent.VK_CONTROL, KeyEvent.VK_ALT, KeyEvent.VK_META -> null
		in 32..96 -> code
		else -> null
	}

	/** Runs [block] on the Swing thread. */
	fun later(block: () -> Unit) = SwingUtilities.invokeLater(block)
}
