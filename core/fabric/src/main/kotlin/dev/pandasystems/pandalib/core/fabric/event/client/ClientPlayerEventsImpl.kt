package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext
import dev.pandasystems.pandalib.core.fabric.event.bindEvent
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents as FabricClientPlayConnectionEvents

internal object ClientPlayerEventsImpl {
	val playerJoin: Event<ClientPlayerJoinEventContext> = FabricClientPlayConnectionEvents.JOIN.bindEvent(
		createListener = { subInvoker ->
			FabricClientPlayConnectionEvents.Join { _, _, client ->
				val player = client.player ?: return@Join
				subInvoker(ClientPlayerJoinEventContext(client, player))
			}
		},
		onInvoke = { _, _ -> }
	)

	val playerLeave: Event<ClientPlayerLeaveEventContext> = FabricClientPlayConnectionEvents.DISCONNECT.bindEvent(
		createListener = { subInvoker ->
			FabricClientPlayConnectionEvents.Disconnect { _, client ->
				subInvoker(ClientPlayerLeaveEventContext(client, client.player))
			}
		},
		onInvoke = { _, _ -> }
	)
}
