package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext
import dev.pandasystems.pandalib.core.fabric.event.bindEvent
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.client.Minecraft

internal object ItemTooltipEventsImpl {
	val tooltip: Event<ItemTooltipEventContext> = ItemTooltipCallback.EVENT.bindEvent(
		createListener = { invoker ->
			ItemTooltipCallback { stack, tooltipContext, tooltipType, lines ->
				invoker(
					ItemTooltipEventContext(
						stack = stack,
						context = tooltipContext,
						flag = tooltipType,
						lines = lines,
						player = Minecraft.getInstance().player,
					)
				)
			}
		},
		onInvoke = { ctx, invoker ->
			invoker.getTooltip(ctx.stack, ctx.context, ctx.flag, ctx.lines)
		},
	)
}
