package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Cancellable
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent

class ScreenInitEventContext(
	val client: Minecraft,
	val screen: Screen,
	val width: Int,
	val height: Int,
	private val widgetAdder: (AbstractWidget) -> Unit = {},
	private val widgetRemover: (AbstractWidget) -> Unit = {},
) {
	fun addWidget(widget: AbstractWidget) {
		widgetAdder(widget)
	}

	fun removeWidget(widget: AbstractWidget) {
		widgetRemover(widget)
	}
}

class ScreenRenderEventContext(
	val screen: Screen,
	val graphics: GuiGraphicsExtractor,
	val mouseX: Int,
	val mouseY: Int,
	val partialTick: Float,
)

class ScreenCloseEventContext(
	val screen: Screen,
)

class ScreenKeyEventContext @JvmOverloads constructor(
	val screen: Screen,
	val keyEvent: KeyEvent,
	override var isCanceled: Boolean = false,
) : Cancellable

class ScreenCharTypedEventContext @JvmOverloads constructor(
	val screen: Screen,
	val characterEvent: CharacterEvent,
	override var isCanceled: Boolean = false,
) : Cancellable

class ScreenMouseButtonEventContext @JvmOverloads constructor(
	val screen: Screen,
	val mouseButtonEvent: MouseButtonEvent,
	override var isCanceled: Boolean = false,
) : Cancellable

class ScreenMouseScrollEventContext @JvmOverloads constructor(
	val screen: Screen,
	val mouseX: Double,
	val mouseY: Double,
	val scrollDeltaX: Double,
	val scrollDeltaY: Double,
	override var isCanceled: Boolean = false,
) : Cancellable

object ScreenEvents {
	@JvmStatic
	val beforeInit: Event<ScreenInitEventContext>
		get() = CorePlatforms.client.events.screenBeforeInit

	@JvmStatic
	val afterInit: Event<ScreenInitEventContext>
		get() = CorePlatforms.client.events.screenAfterInit

	@JvmStatic
	val beforeRender: Event<ScreenRenderEventContext>
		get() = CorePlatforms.client.events.screenBeforeRender

	@JvmStatic
	val afterRender: Event<ScreenRenderEventContext>
		get() = CorePlatforms.client.events.screenAfterRender

	@JvmStatic
	val close: Event<ScreenCloseEventContext>
		get() = CorePlatforms.client.events.screenClose

	@JvmStatic
	val keyPressed: Event<ScreenKeyEventContext>
		get() = CorePlatforms.client.events.screenKeyPressed

	@JvmStatic
	val keyReleased: Event<ScreenKeyEventContext>
		get() = CorePlatforms.client.events.screenKeyReleased

	@JvmStatic
	val charTyped: Event<ScreenCharTypedEventContext>
		get() = CorePlatforms.client.events.screenCharTyped

	@JvmStatic
	val mouseClicked: Event<ScreenMouseButtonEventContext>
		get() = CorePlatforms.client.events.screenMouseClicked

	@JvmStatic
	val mouseReleased: Event<ScreenMouseButtonEventContext>
		get() = CorePlatforms.client.events.screenMouseReleased

	@JvmStatic
	val mouseScrolled: Event<ScreenMouseScrollEventContext>
		get() = CorePlatforms.client.events.screenMouseScrolled
}
