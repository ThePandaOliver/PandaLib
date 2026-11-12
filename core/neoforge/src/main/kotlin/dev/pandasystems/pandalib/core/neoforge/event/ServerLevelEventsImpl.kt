package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.level.LevelEvent

internal object ServerLevelEventsImpl {
	val levelLoad: Event<ServerLevelEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLevelEventContext(it.level) },
		convertFromCtx = { LevelEvent.Load(it.level) }
	)

	val levelUnload: Event<ServerLevelEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLevelEventContext(it.level) },
		convertFromCtx = { LevelEvent.Unload(it.level) }
	)
}
