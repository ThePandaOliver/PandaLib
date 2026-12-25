package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.forge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.GameShuttingDownEvent

internal object ClientLifecycleEventsImpl {
	val started: Event<ClientLifecycleEventContext> = event()

	val stopping: Event<ClientLifecycleEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<GameShuttingDownEvent, ClientLifecycleEventContext>(
			convertToCtx = { ClientLifecycleEventContext(Minecraft.getInstance()) },
		)
}
