package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.server.ServerStartedEvent
import net.neoforged.neoforge.event.server.ServerStartingEvent
import net.neoforged.neoforge.event.server.ServerStoppedEvent
import net.neoforged.neoforge.event.server.ServerStoppingEvent

internal object ServerLifecycleEventsImpl {
	val starting: Event<ServerLifecycleEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStartingEvent(it.server) }
	)

	val started: Event<ServerLifecycleEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStartedEvent(it.server) }
	)

	val stopping: Event<ServerLifecycleEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStoppingEvent(it.server) }
	)

	val stopped: Event<ServerLifecycleEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStoppedEvent(it.server) }
	)
}
