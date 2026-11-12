package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.ServerTickEvent

internal object ServerTickEventsImpl {
	val preServerTick: Event<ServerTickEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerTickEventContext(it.server) },
		convertFromCtx = { ServerTickEvent.Pre({ true }, it.server) }
	)

	val postServerTick: Event<ServerTickEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerTickEventContext(it.server) },
		convertFromCtx = { ServerTickEvent.Post({ true }, it.server) }
	)
}
