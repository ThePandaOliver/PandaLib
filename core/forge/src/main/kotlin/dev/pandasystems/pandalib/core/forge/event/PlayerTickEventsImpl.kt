package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerTickEventContext
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.TickEvent

internal object PlayerTickEventsImpl {
	val prePlayerTick: Event<PlayerTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.PlayerTickEvent, PlayerTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.START) return@bindFilteredEvent null
				PlayerTickEventContext(event.player)
			},
		)

	val postPlayerTick: Event<PlayerTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.PlayerTickEvent, PlayerTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.END) return@bindFilteredEvent null
				PlayerTickEventContext(event.player)
			},
		)
}
