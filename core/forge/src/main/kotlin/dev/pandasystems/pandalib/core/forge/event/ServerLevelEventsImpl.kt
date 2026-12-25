package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.level.LevelEvent

internal object ServerLevelEventsImpl {
	val levelLoad: Event<ServerLevelEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<LevelEvent.Load, ServerLevelEventContext>(
		convertToCtx = { event ->
			if (event.level.isClientSide()) null else ServerLevelEventContext(event.level)
		},
		onInvoke = { ctx ->
			MinecraftForge.EVENT_BUS.post(LevelEvent.Load(ctx.level))
			ctx
		}
	)

	val levelUnload: Event<ServerLevelEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<LevelEvent.Unload, ServerLevelEventContext>(
		convertToCtx = { event ->
			if (event.level.isClientSide()) null else ServerLevelEventContext(event.level)
		},
		onInvoke = { ctx ->
			MinecraftForge.EVENT_BUS.post(LevelEvent.Unload(ctx.level))
			ctx
		}
	)
}

