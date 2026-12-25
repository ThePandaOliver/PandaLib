package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelTickEventContext
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import net.minecraft.server.level.ServerLevel
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.TickEvent

internal object ServerTickEventsImpl {
	val preServerTick: Event<ServerTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.ServerTickEvent, ServerTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.START) return@bindFilteredEvent null
				ServerTickEventContext(event.server)
			},
		)

	val postServerTick: Event<ServerTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.ServerTickEvent, ServerTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.END) return@bindFilteredEvent null
				ServerTickEventContext(event.server)
			},
		)

	val preServerLevelTick: Event<ServerLevelTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.LevelTickEvent, ServerLevelTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.START) return@bindFilteredEvent null
				val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
				ServerLevelTickEventContext(serverLevel)
			},
		)

	val postServerLevelTick: Event<ServerLevelTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.LevelTickEvent, ServerLevelTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.END) return@bindFilteredEvent null
				val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
				ServerLevelTickEventContext(serverLevel)
			},
		)
}

