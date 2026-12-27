package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext
import dev.pandasystems.pandalib.core.forge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.common.MinecraftForge

internal object ClientPlayerEventsImpl {
	val playerJoin: Event<ClientPlayerJoinEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ClientPlayerNetworkEvent.LoggingIn, ClientPlayerJoinEventContext>(
			convertToCtx = { event ->
				ClientPlayerJoinEventContext(Minecraft.getInstance(), event.player)
			}
		)

	val playerLeave: Event<ClientPlayerLeaveEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<ClientPlayerNetworkEvent.LoggingOut, ClientPlayerLeaveEventContext>(
			convertToCtx = { event ->
				ClientPlayerLeaveEventContext(Minecraft.getInstance(), event.player)
			}
		)
}
