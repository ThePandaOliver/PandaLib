package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ScreenCharTypedEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCloseEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenInitEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenKeyEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseButtonEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseScrollEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenRenderEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.fabric.event.FabricEventPhases
import dev.pandasystems.pandalib.core.fabric.event.bindEvent
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents as FabricScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import java.util.concurrent.atomic.AtomicBoolean

internal object ScreenEventsImpl {
	private val initialized = AtomicBoolean(false)

	val beforeInit: Event<ScreenInitEventContext> = FabricScreenEvents.BEFORE_INIT.bindEvent(
		createListener = { invoker ->
			FabricScreenEvents.BeforeInit { client, screen, scaledWidth, scaledHeight ->
				invoker(
					ScreenInitEventContext(
						client = client,
						screen = screen,
						width = scaledWidth,
						height = scaledHeight,
						widgetAdder = { widget -> Screens.getWidgets(screen).add(widget) },
						widgetRemover = { widget -> Screens.getWidgets(screen).remove(widget) },
					)
				)
			}
		},
		onInvoke = { ctx, invoker ->
			invoker.beforeInit(ctx.client, ctx.screen, ctx.width, ctx.height)
		},
	)

	val afterInit: Event<ScreenInitEventContext> = FabricScreenEvents.AFTER_INIT.bindEvent(
		createListener = { invoker ->
			FabricScreenEvents.AfterInit { client, screen, scaledWidth, scaledHeight ->
				invoker(
					ScreenInitEventContext(
						client = client,
						screen = screen,
						width = scaledWidth,
						height = scaledHeight,
						widgetAdder = { widget -> Screens.getWidgets(screen).add(widget) },
						widgetRemover = { widget -> Screens.getWidgets(screen).remove(widget) },
					)
				)
			}
		},
		onInvoke = { ctx, invoker ->
			invoker.afterInit(ctx.client, ctx.screen, ctx.width, ctx.height)
		},
	)

	val beforeRender: Event<ScreenRenderEventContext> = event()
	val afterRender: Event<ScreenRenderEventContext> = event()
	val close: Event<ScreenCloseEventContext> = event()
	val keyPressed: Event<ScreenKeyEventContext> = event()
	val keyReleased: Event<ScreenKeyEventContext> = event()
	val charTyped: Event<ScreenCharTypedEventContext> = event()
	val mouseClicked: Event<ScreenMouseButtonEventContext> = event()
	val mouseReleased: Event<ScreenMouseButtonEventContext> = event()
	val mouseScrolled: Event<ScreenMouseScrollEventContext> = event()

	init {
		initialize()
	}

	internal fun initialize() {
		if (!initialized.compareAndSet(false, true)) return

		FabricEventPhases.ensurePhasesConfigured(FabricScreenEvents.AFTER_INIT)
		FabricScreenEvents.AFTER_INIT.register(
			FabricEventPhases.SETUP,
			FabricScreenEvents.AfterInit { _, screen, _, _ ->
				FabricScreenEvents.beforeExtract(screen).register { targetScreen, graphics ->
					beforeRender.invoke(
						ScreenRenderEventContext(targetScreen, graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks())
					)
				}

				FabricScreenEvents.afterExtract(screen).register { targetScreen, graphics ->
					afterRender.invoke(
						ScreenRenderEventContext(targetScreen, graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks())
					)
				}

				FabricScreenEvents.remove(screen).register { targetScreen ->
					close.invoke(ScreenCloseEventContext(targetScreen))
				}

				ScreenKeyboardEvents.allowKeyPress(screen).register { targetScreen, keyEvent ->
					!keyPressed.invoke(ScreenKeyEventContext(targetScreen, keyEvent)).isCanceled
				}

				ScreenKeyboardEvents.allowKeyRelease(screen).register { targetScreen, keyEvent ->
					!keyReleased.invoke(ScreenKeyEventContext(targetScreen, keyEvent)).isCanceled
				}

				ScreenKeyboardEvents.allowCharType(screen).register { targetScreen, characterEvent ->
					!charTyped.invoke(ScreenCharTypedEventContext(targetScreen, characterEvent)).isCanceled
				}

				ScreenMouseEvents.allowMouseClick(screen).register { targetScreen, mouseButtonEvent ->
					!mouseClicked.invoke(ScreenMouseButtonEventContext(targetScreen, mouseButtonEvent)).isCanceled
				}

				ScreenMouseEvents.allowMouseRelease(screen).register { targetScreen, mouseButtonEvent ->
					!mouseReleased.invoke(ScreenMouseButtonEventContext(targetScreen, mouseButtonEvent)).isCanceled
				}

				ScreenMouseEvents.allowMouseScroll(screen).register { targetScreen, mouseX, mouseY, horizontalAmount, verticalAmount ->
					!mouseScrolled.invoke(
						ScreenMouseScrollEventContext(
							screen = targetScreen,
							mouseX = mouseX,
							mouseY = mouseY,
							scrollDeltaX = horizontalAmount,
							scrollDeltaY = verticalAmount,
						)
					).isCanceled
				}
			}
		)
	}
}
