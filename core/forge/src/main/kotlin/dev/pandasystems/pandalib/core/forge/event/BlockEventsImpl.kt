package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.BlockPlaceEventContext
import dev.pandasystems.pandalib.core.event.Event
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.level.BlockEvent

internal object BlockEventsImpl {
	val blockPlace: Event<BlockPlaceEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<BlockEvent.EntityPlaceEvent, BlockPlaceEventContext>(
		convertToCtx = { event ->
			BlockPlaceEventContext(
				level = event.level,
				pos = event.pos,
				placedState = event.placedBlock,
				placedAgainst = event.placedAgainst,
				entity = event.entity,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.isCanceled) {
				event.isCanceled = true
			}
		}
	)
}
