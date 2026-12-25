package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext
import dev.pandasystems.pandalib.core.forge.event.bindFilteredEvent
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.player.ItemTooltipEvent

internal object ItemTooltipEventsImpl {
	val tooltip: Event<ItemTooltipEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ItemTooltipEvent, ItemTooltipEventContext>(
			convertToCtx = { event ->
				ItemTooltipEventContext(
					stack = event.itemStack,
					flag = event.flags,
					lines = event.toolTip,
					player = event.entity,
				)
			},
		)
}
