package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext
import dev.pandasystems.pandalib.core.neoforge.event.bindFilteredEvent
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent

internal object ItemTooltipEventsImpl {
	val tooltip: Event<ItemTooltipEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<ItemTooltipEvent, ItemTooltipEventContext>(
			convertToCtx = { event ->
				ItemTooltipEventContext(
					stack = event.itemStack,
					context = event.context,
					flag = event.flags,
					lines = event.toolTip,
					player = event.entity,
				)
			},
		)
}
