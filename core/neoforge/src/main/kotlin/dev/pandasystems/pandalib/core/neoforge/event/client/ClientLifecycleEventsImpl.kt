package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.neoforge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.GameShuttingDownEvent

internal object ClientLifecycleEventsImpl {
	val started: Event<ClientLifecycleEventContext> = event()

	val stopping: Event<ClientLifecycleEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<GameShuttingDownEvent, ClientLifecycleEventContext>(
			convertToCtx = { ClientLifecycleEventContext(Minecraft.getInstance()) },
		)
}
