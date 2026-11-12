package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContextForge
import dev.pandasystems.pandalib.core.event.event
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.PlayerEvent

internal object ServerPlayerEventsImpl {
	val playerServerJoin: Event<ServerPlayerConnectionEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerPlayerConnectionEventContext(it.entity) },
		convertFromCtx = { PlayerEvent.PlayerLoggedInEvent(it.player) }
	)

	val playerServerLeave: Event<ServerPlayerConnectionEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerPlayerConnectionEventContext(it.entity) },
		convertFromCtx = { PlayerEvent.PlayerLoggedOutEvent(it.player) }
	)

	val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerPlayerRespawnEventContextForge(it.entity) },
		convertFromCtx = { PlayerEvent.PlayerRespawnEvent(it.player, false) }
	)

	val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext> = event()
	val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext> = event()
	val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext> = event()
}
