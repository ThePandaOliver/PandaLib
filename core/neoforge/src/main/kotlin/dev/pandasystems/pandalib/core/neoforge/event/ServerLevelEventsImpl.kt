package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.level.LevelEvent

internal object ServerLevelEventsImpl {
	val levelLoad: Event<ServerLevelEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<LevelEvent.Load, ServerLevelEventContext>(
		convertToCtx = { event ->
			if (event.level.isClientSide()) null else ServerLevelEventContext(event.level)
		},
		onInvoke = { ctx ->
			NeoForge.EVENT_BUS.post(LevelEvent.Load(ctx.level))
			ctx
		}
	)

	val levelUnload: Event<ServerLevelEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<LevelEvent.Unload, ServerLevelEventContext>(
		convertToCtx = { event ->
			if (event.level.isClientSide()) null else ServerLevelEventContext(event.level)
		},
		onInvoke = { ctx ->
			NeoForge.EVENT_BUS.post(LevelEvent.Unload(ctx.level))
			ctx
		}
	)
}

