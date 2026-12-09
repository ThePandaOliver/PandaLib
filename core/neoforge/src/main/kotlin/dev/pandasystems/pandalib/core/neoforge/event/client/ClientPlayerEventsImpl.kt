package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext
import dev.pandasystems.pandalib.core.neoforge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent
import net.neoforged.neoforge.common.NeoForge

internal object ClientPlayerEventsImpl {
	val playerJoin: Event<ClientPlayerJoinEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<ClientPlayerNetworkEvent.LoggingIn, ClientPlayerJoinEventContext>(
			convertToCtx = { event ->
				ClientPlayerJoinEventContext(Minecraft.getInstance(), event.player)
			}
		)

	val playerLeave: Event<ClientPlayerLeaveEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<ClientPlayerNetworkEvent.LoggingOut, ClientPlayerLeaveEventContext>(
			convertToCtx = { event ->
				ClientPlayerLeaveEventContext(Minecraft.getInstance(), event.player)
			}
		)
}
