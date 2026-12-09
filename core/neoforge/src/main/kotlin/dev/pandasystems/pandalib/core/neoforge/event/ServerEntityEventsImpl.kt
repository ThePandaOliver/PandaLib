package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerEntityEventContext
import net.minecraft.server.level.ServerLevel
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent

internal object ServerEntityEventsImpl {
	val entityLoad: Event<ServerEntityEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<EntityJoinLevelEvent, ServerEntityEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			ServerEntityEventContext(event.entity, serverLevel)
		}
	)

	val entityUnload: Event<ServerEntityEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<EntityLeaveLevelEvent, ServerEntityEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			ServerEntityEventContext(event.entity, serverLevel)
		}
	)
}
