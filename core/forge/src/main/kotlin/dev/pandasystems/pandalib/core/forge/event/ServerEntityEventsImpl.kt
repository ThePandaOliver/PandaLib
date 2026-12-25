package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerEntityEventContext
import net.minecraft.server.level.ServerLevel
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.EntityJoinLevelEvent
import net.minecraftforge.event.entity.EntityLeaveLevelEvent

internal object ServerEntityEventsImpl {
	val entityLoad: Event<ServerEntityEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<EntityJoinLevelEvent, ServerEntityEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			ServerEntityEventContext(event.entity, serverLevel)
		}
	)

	val entityUnload: Event<ServerEntityEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<EntityLeaveLevelEvent, ServerEntityEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			ServerEntityEventContext(event.entity, serverLevel)
		}
	)
}
