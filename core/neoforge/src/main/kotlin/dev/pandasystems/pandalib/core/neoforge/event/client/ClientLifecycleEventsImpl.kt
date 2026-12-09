package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.neoforge.event.bindEvent
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent
import net.neoforged.neoforge.common.NeoForge

internal object ClientLifecycleEventsImpl {
	val started: Event<ClientLifecycleEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ClientLifecycleEventContext(it.client) },
		convertFromCtx = { ClientStartedEvent(it.client) }
	)

	val stopping: Event<ClientLifecycleEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ClientLifecycleEventContext(it.client) },
		convertFromCtx = { ClientStoppingEvent(it.client) }
	)
}
