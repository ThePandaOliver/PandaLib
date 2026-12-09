package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerTickEventContext
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.PlayerTickEvent

internal object PlayerTickEventsImpl {
	val prePlayerTick: Event<PlayerTickEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { PlayerTickEventContext(it.entity) },
		convertFromCtx = { PlayerTickEvent.Pre(it.player) }
	)

	val postPlayerTick: Event<PlayerTickEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { PlayerTickEventContext(it.entity) },
		convertFromCtx = { PlayerTickEvent.Post(it.player) }
	)
}
