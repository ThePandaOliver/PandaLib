package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.input.Keys
import com.mojang.blaze3d.platform.cursor.CursorType
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.interactive.Button
import dev.pandasystems.pandalib.ui.components.interactive.Checkbox
import dev.pandasystems.pandalib.ui.components.interactive.Slider
import dev.pandasystems.pandalib.ui.components.interactive.TextClipboard
import dev.pandasystems.pandalib.ui.components.interactive.TextField
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.components.layout.LazyColumn
import dev.pandasystems.pandalib.ui.components.layout.ScrollableColumn
import dev.pandasystems.pandalib.ui.components.layout.Spacer
import dev.pandasystems.pandalib.ui.components.layout.rememberLazyListState
import dev.pandasystems.pandalib.ui.components.layout.rememberScrollState
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.LocalNavigationRegistry
import dev.pandasystems.pandalib.ui.dsl.NavigationHandlerRegistry
import dev.pandasystems.pandalib.ui.dsl.compositionLocalOf
import dev.pandasystems.pandalib.ui.input.BackHandler
import dev.pandasystems.pandalib.ui.input.CharInputEvent
import dev.pandasystems.pandalib.ui.input.CloseHandler
import dev.pandasystems.pandalib.ui.input.DismissHandler
import dev.pandasystems.pandalib.ui.input.FocusManager
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.input.UiSoundFeedback
import dev.pandasystems.pandalib.ui.input.clickable
import dev.pandasystems.pandalib.ui.input.focusable
import dev.pandasystems.pandalib.ui.input.pointerInput
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.clipToBounds
import dev.pandasystems.pandalib.ui.modifier.offset
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.ContentDrawScope
import dev.pandasystems.pandalib.ui.render.DrawModifier
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.unit.IntSize
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private object FakeTextMeasurer : TextMeasurer {
	override val lineHeight: Int = 9
	override fun width(text: String): Int = text.length * 6
	override fun width(text: Component): Int = text.string.length * 6
	override fun split(text: FormattedText, maxWidth: Int): List<FormattedCharSequence> {
		val s = text.string
		val charsPerLine = (maxWidth / 6).coerceAtLeast(1)
		return s.chunked(charsPerLine).map { Component.literal(it).visualOrderText }
	}
}

private class InMemoryClipboard(var content: String = "") : TextClipboard {
	override fun getText(): String = content
	override fun setText(text: String) {
		content = text
	}
}

private class FakeContentDrawScope(override val size: IntSize) : ContentDrawScope {
	override val font: Font? = null
	override val graphics: GuiGraphicsExtractor? = null
	val filledRects = mutableListOf<IntArray>()

	override fun drawContent() {}
	override fun fillRect(x: Int, y: Int, width: Int, height: Int, color: Int) {
		filledRects += intArrayOf(x, y, width, height, color)
	}
	override fun fillGradient(x: Int, y: Int, width: Int, height: Int, topColor: Int, bottomColor: Int) {}
	override fun drawBorder(x: Int, y: Int, width: Int, height: Int, thickness: Int, color: Int) {}
	override fun drawSprite(sprite: Identifier, x: Int, y: Int, width: Int, height: Int, color: Int) {}
	override fun drawTexture(
		texture: Identifier,
		x: Int,
		y: Int,
		u: Float,
		v: Float,
		width: Int,
		height: Int,
		srcWidth: Int,
		srcHeight: Int,
		textureWidth: Int,
		textureHeight: Int,
		color: Int
	) {}
	override fun drawText(text: String, x: Int, y: Int, color: Int, shadow: Boolean) {}
	override fun drawText(text: Component, x: Int, y: Int, color: Int, shadow: Boolean) {}
	override fun drawText(text: FormattedCharSequence, x: Int, y: Int, color: Int, shadow: Boolean) {}
	override fun drawItem(stack: ItemStack, x: Int, y: Int, decorations: Boolean, countText: String?) {}
	override fun setTooltip(text: Component, screenX: Int, screenY: Int) {}
	override fun setTooltip(lines: List<FormattedCharSequence>, screenX: Int, screenY: Int) {}
	override fun setTooltip(stack: ItemStack, screenX: Int, screenY: Int) {}
	override fun requestCursor(cursorType: CursorType) {}
	override fun clipRect(x: Int, y: Int, width: Int, height: Int, block: () -> Unit) = block()
	override fun translate(dx: Float, dy: Float, block: () -> Unit) = block()
}

private fun invokeDrawModifiers(node: UiNode): List<IntArray> {
	val allRects = mutableListOf<IntArray>()
	var coord: UiNode.NodeCoordinator? = node.coordinatorChain
	while (coord != null) {
		val element = coord.element
		if (element is DrawModifier) {
			val scope = FakeContentDrawScope(IntSize(coord.width, coord.height))
			with(element) { scope.draw() }
			allRects += scope.filledRects
		}
		coord = coord.next
	}
	return allRects
}

class InputAndWidgetsTest {
	@Test
	fun `pointer input respects reverse draw order, clipToBounds, hover, and drag capture`() {
		UiSoundFeedback.clickSoundPlayer = {}
		val focusManager = FocusManager()
		val dispatcher = InputDispatcher(focusManager)

		val events = mutableListOf<String>()
		var bottomHover = false

		val host = CompositionHost {
			Box(modifier = Modifier.size(100, 100)) {
				// Bottom overlapping sibling
				Spacer(
					Modifier
						.size(60, 60)
						.clickable(playClickSound = false, onHoverChanged = { bottomHover = it }) {
							events += "bottom"
						}
				)
				// Top overlapping sibling inside a clipped 30x30 box
				Box(modifier = Modifier.size(30, 30).clipToBounds()) {
					Spacer(
						Modifier
							.size(50, 50)
							.pointerInput { event, _ ->
								when (event) {
									is PointerEvent.Press -> {
										events += "top-press"
										true
									}
									is PointerEvent.Drag -> {
										events += "top-drag"
										true
									}
									is PointerEvent.Release -> {
										events += "top-release"
										true
									}
									else -> false
								}
							}
					)
				}
			}
		}

		host.layout(100, 100)

		// Point (20, 20) is inside clipped top box -> top catches press, drags outside (80, 80) still captured!
		dispatcher.updateHover(host.rootNode, 20.0, 20.0)
		assertFalse(bottomHover)
		assertTrue(dispatcher.dispatchPress(host.rootNode, PointerEvent.Press(20.0, 20.0, 0)))
		assertTrue(dispatcher.dispatchDrag(PointerEvent.Drag(80.0, 80.0, 0, 10.0, 10.0)))
		assertTrue(dispatcher.dispatchRelease(host.rootNode, PointerEvent.Release(80.0, 80.0, 0)))
		assertEquals(listOf("top-press", "top-drag", "top-release"), events)

		// Point (40, 40) is outside the 30x30 clipToBounds, so it falls through to bottom sibling!
		events.clear()
		dispatcher.updateHover(host.rootNode, 40.0, 40.0)
		assertTrue(bottomHover)
		assertTrue(dispatcher.dispatchPress(host.rootNode, PointerEvent.Press(40.0, 40.0, 0)))
		assertTrue(dispatcher.dispatchRelease(host.rootNode, PointerEvent.Release(40.0, 40.0, 0)))
		assertEquals(listOf("bottom"), events)

		host.dispose()
	}

	@Test
	fun `Button, Checkbox, and Slider handle pointer and keyboard interaction`() {
		UiSoundFeedback.clickSoundPlayer = {}
		val focusManager = FocusManager()
		val dispatcher = InputDispatcher(focusManager)

		var clicks = 0
		val checked = mutableStateOf(false)
		val sliderVal = mutableStateOf(0f)

		val host = CompositionHost {
			Column {
				Button(
					onClick = { clicks++ },
					modifier = Modifier.size(80, 20),
					playClickSound = false
				) {
					Text("Go", textMeasurer = FakeTextMeasurer)
				}
				Checkbox(
					checked = checked.value,
					onCheckedChange = { checked.value = it },
					playClickSound = false
				)
				Slider(
					value = sliderVal.value,
					onValueChange = { sliderVal.value = it },
					valueRange = 0f..100f,
					steps = 9,
					modifier = Modifier.size(108, 20),
					playReleaseSound = false
				)
			}
		}

		host.layout(200, 200)

		// Click button at (10, 10)
		assertTrue(dispatcher.dispatchPress(host.rootNode, PointerEvent.Press(10.0, 10.0, 0)))
		assertTrue(dispatcher.dispatchRelease(host.rootNode, PointerEvent.Release(10.0, 10.0, 0)))
		assertEquals(1, clicks)

		// Tab focus to button and press Enter
		assertTrue(focusManager.moveFocus(host.rootNode, forward = true))
		assertTrue(focusManager.dispatchKeyEvent(KeyInputEvent(Keys.ENTER, 0, 0, isDown = true)))
		assertEquals(2, clicks)

		// Click checkbox at (8, 28)
		assertTrue(dispatcher.dispatchPress(host.rootNode, PointerEvent.Press(8.0, 28.0, 0)))
		assertTrue(dispatcher.dispatchRelease(host.rootNode, PointerEvent.Release(8.0, 28.0, 0)))
		assertTrue(checked.value)

		// Drag slider (y = 37..57, width = 108 -> handle=8, usableWidth=100, center of handle at x=4..104)
		assertTrue(dispatcher.dispatchPress(host.rootNode, PointerEvent.Press(54.0, 45.0, 0)))
		assertEquals(50f, sliderVal.value)
		assertTrue(dispatcher.dispatchDrag(PointerEvent.Drag(104.0, 45.0, 0, 50.0, 0.0)))
		assertEquals(100f, sliderVal.value)
		assertTrue(dispatcher.dispatchRelease(host.rootNode, PointerEvent.Release(104.0, 45.0, 0)))

		host.dispose()
	}

	@Test
	fun `TextField handles typing, backspace, selection, and clipboard shortcuts`() {
		val focusManager = FocusManager()
		val dispatcher = InputDispatcher(focusManager)
		val clipboard = InMemoryClipboard("World")
		val textState = mutableStateOf("Hi")

		val host = CompositionHost {
			TextField(
				value = textState.value,
				onValueChange = { textState.value = it },
				modifier = Modifier.size(120, 20),
				clipboard = clipboard,
				textMeasurer = FakeTextMeasurer
			)
		}

		host.layout(200, 200)

		// Click TextField to focus
		assertTrue(dispatcher.dispatchPress(host.rootNode, PointerEvent.Press(50.0, 10.0, 0)))
		dispatcher.dispatchRelease(host.rootNode, PointerEvent.Release(50.0, 10.0, 0))
		host.layout(200, 200)

		// Type '!'
		assertTrue(focusManager.dispatchCharEvent(CharInputEvent('!'.code)))
		assertEquals("Hi!", textState.value)
		host.layout(200, 200)

		// Backspace deletes '!'
		assertTrue(focusManager.dispatchKeyEvent(KeyInputEvent(Keys.BACKSPACE, 0, 0, isDown = true)))
		assertEquals("Hi", textState.value)
		host.layout(200, 200)

		// Ctrl+A then Ctrl+V replaces "Hi" with "World"
		assertTrue(focusManager.dispatchKeyEvent(KeyInputEvent(Keys.A, 0, 2, isDown = true)))
		assertTrue(focusManager.dispatchKeyEvent(KeyInputEvent(Keys.V, 0, 2, isDown = true)))
		assertEquals("World", textState.value)

		host.dispose()
	}

	@Test
	fun `ScrollableColumn scrolls children and LazyColumn virtualizes offscreen items`() {
		val focusManager = FocusManager()
		val dispatcher = InputDispatcher(focusManager)
		val composedIndices = mutableSetOf<Int>()

		val host = CompositionHost {
			val scrollState = rememberScrollState()
			val lazyState = rememberLazyListState(estimatedItemHeight = 20)
			Column {
				ScrollableColumn(
					modifier = Modifier.size(100, 40),
					state = scrollState,
					showScrollbar = false
				) {
					repeat(5) {
						Spacer(Modifier.size(80, 20))
					}
				}
				LazyColumn(
					modifier = Modifier.size(100, 60),
					state = lazyState,
					showScrollbar = false
				) {
					items(1000) { idx ->
						composedIndices += idx
						Spacer(Modifier.size(80, 20))
					}
				}
			}
		}

		host.layout(200, 200)
		// ScrollableColumn: 5 * 20 = 100 content inside 40 viewport -> maxScroll = 60
		assertTrue(dispatcher.dispatchMouseScrolled(host.rootNode, 10.0, 10.0, 0.0, -1.0))
		host.layout(200, 200)
		val scrollCol = host.rootNode.children.single().children[0]
		assertEquals(-18, scrollCol.children[0].y)

		// LazyColumn: 1000 items, 60px viewport -> only initial small window composed!
		assertTrue(composedIndices.size < 15)
		assertTrue(0 in composedIndices)
		assertFalse(500 in composedIndices)

		host.dispose()
	}

	@Test
	fun `ScrollableColumn and LazyColumn draw scrollbars safely when viewport height is under 16px`() {
		val host = CompositionHost {
			Column {
				ScrollableColumn(
					modifier = Modifier.size(100, 13),
					showScrollbar = true
				) {
					repeat(5) {
						Spacer(Modifier.size(80, 20))
					}
				}
				LazyColumn(
					modifier = Modifier.size(100, 13),
					showScrollbar = true
				) {
					items(5) {
						Spacer(Modifier.size(80, 20))
					}
				}
			}
		}

		host.layout(200, 200)
		val col = host.rootNode.children.single()
		val scrollRects = invokeDrawModifiers(col.children[0])
		val lazyRects = invokeDrawModifiers(col.children[1])

		// Track (13px tall) + thumb (clamped cleanly to <= 13px without IllegalArgumentException)
		assertEquals(2, scrollRects.size)
		assertTrue(scrollRects[1][3] in 1..13)
		assertEquals(2, lazyRects.size)
		assertTrue(lazyRects[1][3] in 1..13)

		host.dispose()
	}

	@Test
	fun `FocusManager traverses focusables forward and backward`() {
		val focusManager = FocusManager()
		val focusLog = mutableListOf<String>()

		val host = CompositionHost {
			Column {
				Spacer(Modifier.size(10, 10).focusable { if (it) focusLog += "A" })
				Spacer(Modifier.size(10, 10).focusable(enabled = false) { if (it) focusLog += "Disabled" })
				Spacer(Modifier.size(10, 10).focusable { if (it) focusLog += "B" })
			}
		}

		host.layout(100, 100)
		assertTrue(focusManager.moveFocus(host.rootNode, forward = true))
		assertTrue(focusManager.moveFocus(host.rootNode, forward = true))
		assertTrue(focusManager.moveFocus(host.rootNode, forward = false))
		assertEquals(listOf("A", "B", "A"), focusLog)

		host.dispose()
	}
	@Test
	fun `navigation handlers dispatch LIFO, honor enabled, and unregister on removal`() {
		val log = mutableListOf<String>()
		var showMenu by mutableStateOf(true)
		var menuEnabled by mutableStateOf(true)

		val host = CompositionHost {
			BackHandler { log += "root-back" }
			CloseHandler { log += "root-close" }
			if (showMenu) {
				Box {
					BackHandler(enabled = menuEnabled) { log += "menu-back" }
					CloseHandler(enabled = menuEnabled) { log += "menu-close" }
				}
			}
		}
		val registry = host.navigationRegistry

		assertTrue(registry.dispatchBack())
		assertTrue(registry.dispatchClose())
		assertEquals(listOf("menu-back", "menu-close"), log)

		log.clear()
		menuEnabled = false
		host.recomposeIfNeeded()
		registry.dispatchBack()
		registry.dispatchClose()
		assertEquals(listOf("root-back", "root-close"), log)

		log.clear()
		menuEnabled = true
		host.recomposeIfNeeded()
		registry.dispatchBack()
		assertEquals(listOf("menu-back"), log)

		log.clear()
		showMenu = false
		host.recomposeIfNeeded()
		registry.dispatchBack()
		registry.dispatchClose()
		assertEquals(listOf("root-back", "root-close"), log)

		host.dispose()
		assertFalse(registry.dispatchBack())
		assertFalse(registry.dispatchClose())
	}

	@Test
	fun `handler callbacks stay current across recomposition without re-registering`() {
		val log = mutableListOf<String>()
		var label by mutableStateOf("a")

		val host = CompositionHost {
			val current = label
			BackHandler { log += current }
		}
		host.navigationRegistry.dispatchBack()
		label = "b"
		host.recomposeIfNeeded()
		host.navigationRegistry.dispatchBack()
		assertEquals(listOf("a", "b"), log)

		host.dispose()
	}

	@Test
	fun `DismissHandler responds to both back and close`() {
		var dismissed = 0
		val host = CompositionHost {
			DismissHandler { dismissed++ }
		}
		assertFalse(CompositionHost { }.navigationRegistry.dispatchBack())
		assertTrue(host.navigationRegistry.dispatchBack())
		assertTrue(host.navigationRegistry.dispatchClose())
		assertEquals(2, dismissed)

		host.dispose()
	}
	@Test
	fun `CompositionLocalProvider scopes values to its subtree, including nested groups`() {
		val local = compositionLocalOf { "default" }
		val seen = mutableMapOf<String, String>()
		val scoped = NavigationHandlerRegistry()
		var scopedHits = 0

		val host = CompositionHost {
			seen["outside"] = local.current
			CompositionLocalProvider(local provides "provided", LocalNavigationRegistry provides scoped) {
				seen["inside"] = local.current
				Box {
					seen["nested"] = local.current
					BackHandler { scopedHits++ }
				}
			}
			seen["after"] = local.current
		}

		assertEquals(
			mapOf("outside" to "default", "inside" to "provided", "nested" to "provided", "after" to "default"),
			seen
		)
		assertFalse(host.navigationRegistry.dispatchBack())
		assertTrue(scoped.dispatchBack())
		assertEquals(1, scopedHits)

		host.dispose()
	}
}
