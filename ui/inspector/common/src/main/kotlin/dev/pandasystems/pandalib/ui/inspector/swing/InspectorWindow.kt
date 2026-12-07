package dev.pandasystems.pandalib.ui.inspector.swing

import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorCommand
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorSnapshot
import dev.pandasystems.pandalib.ui.inspector.overlay.SnapshotRow
import java.awt.BorderLayout
import java.awt.Color
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GraphicsEnvironment
import java.awt.GridLayout
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.concurrent.atomic.AtomicReference
import javax.swing.AbstractButton
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTextArea
import javax.swing.JToggleButton
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.UIManager
import javax.swing.WindowConstants
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeCellRenderer
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel

/** The keys the window answers to like the game does, as AWT key codes. */
data class Shortcuts(val toggle: Int?, val switchView: Int?)

/**
 * The inspector's Swing view. The public functions can be called from any thread; everything else happens on Swing's
 * event dispatch thread, which never sees a game object: it gets [InspectorSnapshot]s and [GameWindowState]s and sends
 * [InspectorCommand]s.
 *
 * @param send must be safe to call from the event dispatch thread
 * @param onFailure called once if anything in the window throws
 */
class InspectorWindow(
	private val preferences: InspectorPreferences,
	private val send: (InspectorCommand) -> Unit,
	private val onFailure: (Throwable) -> Unit
) {
	/** Whether one of the window's frames has the keyboard. */
	@Volatile
	var hasFocus: Boolean = false
		private set

	@Volatile
	private var shortcuts = Shortcuts(KeyEvent.VK_F8, KeyEvent.VK_F9)

	private val nextSnapshot = AtomicReference<InspectorSnapshot?>()
	private val nextState = AtomicReference<GameWindowState?>()

	// Everything below belongs to the event dispatch thread
	private var content: Content? = null
	private var frame: JFrame? = null
	private var frameDetached = false
	private var visibleWanted = false
	private var game: GameWindowState? = null
	private var gameHadFocus = false
	private var dispatcher: KeyEventDispatcher? = null
	private val saveLater = Timer(500) { preferences.save() }.apply { isRepeats = false }

	fun open(keys: Shortcuts) {
		shortcuts = keys
		onSwing { visibleWanted = true }
	}

	fun close() = onSwing {
		visibleWanted = false
		disposeFrame()
	}

	/** Only the newest snapshot not yet shown is kept. */
	fun show(snapshot: InspectorSnapshot) {
		if (nextSnapshot.getAndSet(snapshot) != null) return
		onSwing { nextSnapshot.getAndSet(null)?.let { content().show(it) } }
	}

	/** Tells where the game window is now. */
	fun follow(state: GameWindowState) {
		if (nextState.getAndSet(state) != null) return
		onSwing {
			val newest = nextState.getAndSet(null) ?: return@onSwing
			game = newest
			if (visibleWanted) arrange(newest)
		}
	}

	private fun onSwing(action: () -> Unit) {
		SwingUtilities.invokeLater {
			try {
				action()
			} catch (e: Throwable) {
				hasFocus = false
				runCatching { disposeFrame() }
				onFailure(e)
			}
		}
	}

	private fun content(): Content = content ?: run {
		runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
		Content().also { content = it }
	}

	private fun screens(): List<AwtScreen> =
		GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { device ->
			val configuration = device.defaultConfiguration
			val bounds = configuration.bounds
			val insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration)
			AwtScreen(
				Rect(bounds.x, bounds.y, bounds.width, bounds.height),
				configuration.defaultTransform.scaleX,
				Insets(insets.left, insets.top, insets.right, insets.bottom)
			)
		}

	/** Brings the frame in line with the mode and with where the game is. */
	private fun arrange(state: GameWindowState) {
		val screens = screens()
		// Saved bounds that are no longer on a screen send the window back to the game
		val saved = preferences.detachedBounds
		if (preferences.detached && !state.wayland && saved != null && frame == null &&
			!isReachable(saved, screens.map { it.bounds })
		) {
			preferences.detached = false
			preferences.detachedBounds = null
		}
		// Wayland does not let a window be placed
		val detached = preferences.detached || state.wayland

		if (frame != null && frameDetached != detached) disposeFrame()
		val current = frame ?: createFrame(detached, state, screens)
		content().setDetached(detached, canDock = !state.wayland)

		if (detached) {
			if (!current.isVisible) current.isVisible = true
		} else {
			dock(current, state, screens)
		}
		gameHadFocus = state.focused
	}

	private fun dock(window: JFrame, state: GameWindowState, screens: List<AwtScreen>) {
		if (state.minimized) {
			window.isVisible = false
			return
		}
		val monitors = matchMonitors(state.monitors, screens)
		val placement = place(state.frame, monitors, preferences.width, preferences.side) ?: return

		val user = placement.monitor.toUser(placement.bounds)
		if (window.x != user.x || window.y != user.y || window.width != user.width || window.height != user.height) {
			window.setBounds(user.x, user.y, user.width, user.height)
			window.validate()
		}

		// Only the window lying over the game is on top, and only while one of the two is in use
		val onTop = placement.spot == Spot.OVERLAY && (state.focused || hasFocus)
		if (window.isAlwaysOnTop != onTop) window.isAlwaysOnTop = onTop

		if (!window.isVisible) {
			window.isVisible = true
		} else if (state.focused && !gameHadFocus) {
			// The game came to the front, so its panel does too. This does not take the keyboard.
			window.toFront()
		}
	}

	private fun createFrame(detached: Boolean, state: GameWindowState, screens: List<AwtScreen>): JFrame {
		val window = JFrame("PandaLib UI inspector")
		window.defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
		window.isAutoRequestFocus = false
		if (!detached) {
			// A utility window has no task bar entry
			window.type = java.awt.Window.Type.UTILITY
			window.isUndecorated = true
		}
		val panel = content().panel
		panel.border = if (detached) null else BorderFactory.createLineBorder(Color.DARK_GRAY)
		window.contentPane = panel

		window.addWindowListener(object : WindowAdapter() {
			override fun windowClosing(event: WindowEvent) = send(InspectorCommand.Close)
		})
		window.addWindowFocusListener(object : WindowAdapter() {
			override fun windowGainedFocus(event: WindowEvent) {
				hasFocus = true
				// A window lying over the game must now stay on top
				game?.let { if (visibleWanted && !frameDetached) arrange(it) }
			}

			override fun windowLostFocus(event: WindowEvent) {
				hasFocus = false
			}
		})

		if (detached) {
			val saved = preferences.detachedBounds
			if (saved != null && !state.wayland) {
				window.setBounds(saved.x, saved.y, saved.width, saved.height)
			} else {
				window.setSize(preferences.width, 720)
				window.setLocationByPlatform(true)
			}
			window.addComponentListener(object : ComponentAdapter() {
				override fun componentMoved(event: ComponentEvent) = remember()
				override fun componentResized(event: ComponentEvent) = remember()

				private fun remember() {
					if (!window.isVisible || window.extendedState != JFrame.NORMAL) return
					preferences.detachedBounds = Rect(window.x, window.y, window.width, window.height)
					saveLater.restart()
				}
			})
		} else {
			window.setSize(preferences.width, 720)
		}

		dispatcher = KeyEventDispatcher { event -> onKey(window, event) }.also {
			KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(it)
		}
		frame = window
		frameDetached = detached
		return window
	}

	private fun disposeFrame() {
		dispatcher?.let { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(it) }
		dispatcher = null
		if (saveLater.isRunning) {
			saveLater.stop()
			preferences.save()
		}
		frame?.dispose()
		frame = null
		hasFocus = false
	}

	private fun onKey(window: JFrame, event: KeyEvent): Boolean {
		if (event.id != KeyEvent.KEY_PRESSED || SwingUtilities.getWindowAncestor(event.component) !== window &&
			event.component !== window
		) return false
		val command = when (event.keyCode) {
			shortcuts.toggle -> InspectorCommand.Close
			shortcuts.switchView -> InspectorCommand.SwitchView
			KeyEvent.VK_ESCAPE -> InspectorCommand.Escape
			KeyEvent.VK_ALT -> InspectorCommand.SelectParent
			else -> return false
		}
		send(command)
		return true
	}

	private fun setDetachedPreference(detached: Boolean) {
		val hadFocus = hasFocus
		preferences.detached = detached
		preferences.save()
		game?.let(::arrange)
		// The new frame takes over the keyboard. Left to the system it could go to another program, pausing the game.
		if (hadFocus) frame?.let {
			it.isAutoRequestFocus = true
			it.toFront()
			it.requestFocus()
			it.isAutoRequestFocus = false
		}
	}

	private fun setSidePreference(side: Spot) {
		preferences.side = side
		preferences.save()
		game?.let(::arrange)
	}

	/** The components, kept while frames come and go. */
	private inner class Content {
		val panel = JPanel(BorderLayout(0, 4))

		private val boundaries = JCheckBox("Boxes")
		private val flashes = JCheckBox("Flash")
		private val calls = JCheckBox("Calls tree")
		private val pause = JToggleButton("Pause")
		private val slow = JToggleButton("Slow")
		private val detach = JButton("Detach")
		private val side = JComboBox(SIDES.map { it.name.lowercase().replaceFirstChar(Char::uppercase) }.toTypedArray())
		private val root = DefaultMutableTreeNode()
		private val treeModel = DefaultTreeModel(root)
		private val tree = JTree(treeModel)
		private val details = textArea()
		private val timings = textArea()
		private val openSource = JButton("Open in IDE")
		private val message = JLabel(" ")

		private var rows: List<SnapshotRow> = emptyList()
		private var nodes: List<DefaultMutableTreeNode> = emptyList()
		private val collapsed = HashSet<Int>()
		private var detached = false

		/** Set while the code changes components, which must not send commands back. */
		private var applying = false

		init {
			side.selectedIndex = SIDES.indexOf(preferences.side)
			side.toolTipText = "Side of the game to dock on, when there is room"
			side.addActionListener { setSidePreference(SIDES[side.selectedIndex]) }
			val switches = row(boundaries, flashes, calls, side)
			val inGame = JButton("In game")
			val step = JButton("Step")
			val actions = row(pause, step, slow, detach, inGame)
			val top = JPanel(GridLayout(0, 1))
			top.add(switches)
			top.add(actions)

			boundaries.on { send(InspectorCommand.ShowBoundaries(boundaries.isSelected)) }
			flashes.on { send(InspectorCommand.ShowFlashes(flashes.isSelected)) }
			calls.on { send(InspectorCommand.ComposableTree(calls.isSelected)) }
			pause.on { send(InspectorCommand.Pause(pause.isSelected)) }
			slow.on { send(InspectorCommand.SlowMotion(slow.isSelected)) }
			step.on { send(InspectorCommand.Step) }
			inGame.on { send(InspectorCommand.SwitchView) }
			openSource.on { send(InspectorCommand.OpenSource) }
			detach.on { setDetachedPreference(!detached) }

			tree.isRootVisible = false
			tree.showsRootHandles = true
			tree.toggleClickCount = 0
			tree.selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
			(tree.cellRenderer as? DefaultTreeCellRenderer)?.apply {
				leafIcon = null
				openIcon = null
				closedIcon = null
			}
			tree.addTreeSelectionListener {
				if (applying) return@addTreeSelectionListener
				val node = it.newLeadSelectionPath?.lastPathComponent as? DefaultMutableTreeNode
				val row = node?.userObject as? Item ?: return@addTreeSelectionListener
				send(InspectorCommand.Select(row.id))
			}

			val properties = JPanel(BorderLayout())
			val source = JPanel(BorderLayout(6, 0))
			source.add(openSource, BorderLayout.WEST)
			source.add(message, BorderLayout.CENTER)
			properties.add(source, BorderLayout.NORTH)
			properties.add(JScrollPane(details), BorderLayout.CENTER)

			val split = JSplitPane(JSplitPane.VERTICAL_SPLIT, JScrollPane(tree), properties)
			split.resizeWeight = 0.5
			split.border = null

			timings.rows = 3
			timings.border = BorderFactory.createTitledBorder("Hot reloads")

			panel.add(top, BorderLayout.NORTH)
			panel.add(split, BorderLayout.CENTER)
			panel.add(JScrollPane(timings), BorderLayout.SOUTH)
		}

		private fun row(vararg components: java.awt.Component): JPanel {
			val row = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2))
			components.forEach { row.add(it) }
			return row
		}

		private fun textArea() = JTextArea().apply {
			isEditable = false
			lineWrap = true
			wrapStyleWord = true
			font = Font(Font.MONOSPACED, Font.PLAIN, 12)
		}

		private fun AbstractButton.on(action: () -> Unit) {
			addActionListener { if (!applying) action() }
		}

		fun setDetached(detached: Boolean, canDock: Boolean) {
			this.detached = detached
			detach.text = if (detached) "Dock" else "Detach"
			detach.isEnabled = canDock || !detached
			side.isEnabled = !detached
		}

		fun show(snapshot: InspectorSnapshot) {
			applying = true
			try {
				boundaries.isSelected = snapshot.showBoundaries
				flashes.isSelected = snapshot.showFlashes
				calls.isSelected = snapshot.composableTree
				pause.isSelected = snapshot.paused
				pause.text = if (snapshot.paused) "Resume" else "Pause"
				slow.isSelected = snapshot.slow
				openSource.isEnabled = snapshot.canOpenSource
				message.text = snapshot.message.ifEmpty { " " }
				message.toolTipText = snapshot.message.ifEmpty { null }
				if (rows != snapshot.rows) rebuild(snapshot.rows)
				select(snapshot.selected)
				val text = snapshot.details.joinToString("\n")
					.ifEmpty { "Hover a node in the game. Click pins it, scroll or Alt goes to its parent." }
				// Setting equal text would still scroll back to the top
				if (details.text != text) {
					details.text = text
					details.caretPosition = 0
				}
				val reloads = snapshot.timings.joinToString("\n").ifEmpty { "None yet" }
				if (timings.text != reloads) {
					timings.text = reloads
					timings.caretPosition = 0
				}
			} finally {
				applying = false
			}
		}

		private fun rebuild(newRows: List<SnapshotRow>) {
			// What the user closed stays closed
			for ((row, node) in rows.zip(nodes)) {
				if (node.childCount == 0) continue
				if (tree.isExpanded(TreePath(node.path))) collapsed.remove(row.id) else collapsed.add(row.id)
			}
			rows = newRows
			root.removeAllChildren()
			val parents = ArrayList<DefaultMutableTreeNode>()
			nodes = newRows.map { row ->
				val node = DefaultMutableTreeNode(Item(row.id, row.label))
				while (parents.size > row.depth) parents.removeLast()
				(parents.lastOrNull() ?: root).add(node)
				parents.add(node)
				node
			}
			treeModel.reload()
			// Parents come before their children
			for ((row, node) in newRows.zip(nodes)) {
				if (node.childCount > 0 && row.id !in collapsed) tree.expandPath(TreePath(node.path))
			}
		}

		private fun select(index: Int) {
			val node = nodes.getOrNull(index)
			if (node == null) {
				tree.clearSelection()
				return
			}
			val path = TreePath(node.path)
			if (tree.selectionPath == path) return
			tree.selectionPath = path
			tree.scrollPathToVisible(path)
		}
	}

	private class Item(val id: Int, private val label: String) {
		override fun toString(): String = label
	}
}
