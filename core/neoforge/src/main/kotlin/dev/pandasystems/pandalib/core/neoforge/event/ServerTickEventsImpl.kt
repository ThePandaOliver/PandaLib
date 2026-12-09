package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelTickEventContext
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import net.minecraft.server.level.ServerLevel
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.LevelTickEvent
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

	val preServerLevelTick: Event<ServerLevelTickEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<LevelTickEvent.Pre, ServerLevelTickEventContext>(
			convertToCtx = { event ->
				val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
				ServerLevelTickEventContext(serverLevel)
			},
			onInvoke = { ctx ->
				NeoForge.EVENT_BUS.post(LevelTickEvent.Pre({ true }, ctx.level))
				ctx
			}
		)

	val postServerLevelTick: Event<ServerLevelTickEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<LevelTickEvent.Post, ServerLevelTickEventContext>(
			convertToCtx = { event ->
				val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
				ServerLevelTickEventContext(serverLevel)
			},
			onInvoke = { ctx ->
				NeoForge.EVENT_BUS.post(LevelTickEvent.Post({ true }, ctx.level))
				ctx
			}
		)
}

