package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ScreenCharTypedEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCloseEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenInitEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenKeyEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseButtonEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseScrollEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenRenderEventContext
import dev.pandasystems.pandalib.core.forge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.common.MinecraftForge

internal object ScreenEventsImpl {
	val beforeInit: Event<ScreenInitEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.Init.Pre, ScreenInitEventContext>(
			convertToCtx = { event ->
				ScreenInitEventContext(
					client = Minecraft.getInstance(),
					screen = event.screen,
					width = event.screen.width,
					height = event.screen.height,
					widgetAdder = { widget -> event.addListener(widget) },
					widgetRemover = { widget -> event.removeListener(widget) },
				)
			},
		)

	val afterInit: Event<ScreenInitEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.Init.Post, ScreenInitEventContext>(
			convertToCtx = { event ->
				ScreenInitEventContext(
					client = Minecraft.getInstance(),
					screen = event.screen,
					width = event.screen.width,
					height = event.screen.height,
					widgetAdder = { widget -> event.addListener(widget) },
					widgetRemover = { widget -> event.removeListener(widget) },
				)
			},
		)

	val beforeRender: Event<ScreenRenderEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.Render.Pre, ScreenRenderEventContext>(
			convertToCtx = { event ->
				ScreenRenderEventContext(
					screen = event.screen,
					graphics = event.guiGraphics,
					mouseX = event.mouseX,
					mouseY = event.mouseY,
					partialTick = event.partialTick,
				)
			},
		)

	val afterRender: Event<ScreenRenderEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.Render.Post, ScreenRenderEventContext>(
			convertToCtx = { event ->
				ScreenRenderEventContext(
					screen = event.screen,
					graphics = event.guiGraphics,
					mouseX = event.mouseX,
					mouseY = event.mouseY,
					partialTick = event.partialTick,
				)
			},
		)

	val close: Event<ScreenCloseEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.Closing, ScreenCloseEventContext>(
			convertToCtx = { event -> ScreenCloseEventContext(event.screen) },
		)

	val keyPressed: Event<ScreenKeyEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.KeyPressed.Pre, ScreenKeyEventContext>(
			convertToCtx = { event -> ScreenKeyEventContext(event.screen, event.keyCode, event.scanCode, event.modifiers) },
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val keyReleased: Event<ScreenKeyEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.KeyReleased.Pre, ScreenKeyEventContext>(
			convertToCtx = { event -> ScreenKeyEventContext(event.screen, event.keyCode, event.scanCode, event.modifiers) },
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val charTyped: Event<ScreenCharTypedEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.CharacterTyped.Pre, ScreenCharTypedEventContext>(
			convertToCtx = { event -> ScreenCharTypedEventContext(event.screen, event.codePoint, event.modifiers) },
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val mouseClicked: Event<ScreenMouseButtonEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.MouseButtonPressed.Pre, ScreenMouseButtonEventContext>(
			convertToCtx = { event -> ScreenMouseButtonEventContext(event.screen, event.mouseX, event.mouseY, event.button) },
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val mouseReleased: Event<ScreenMouseButtonEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.MouseButtonReleased.Pre, ScreenMouseButtonEventContext>(
			convertToCtx = { event -> ScreenMouseButtonEventContext(event.screen, event.mouseX, event.mouseY, event.button) },
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val mouseScrolled: Event<ScreenMouseScrollEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ScreenEvent.MouseScrolled.Pre, ScreenMouseScrollEventContext>(
			convertToCtx = { event ->
				ScreenMouseScrollEventContext(
					screen = event.screen,
					mouseX = event.mouseX,
					mouseY = event.mouseY,
					scrollDeltaX = 0.0,
					scrollDeltaY = event.scrollDelta,
				)
			},
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)
}
