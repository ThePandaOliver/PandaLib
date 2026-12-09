package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity

data class ServerEntityEventContext(
	val entity: Entity,
	val level: ServerLevel,
)

object ServerEntityEvents {
	@JvmStatic
	val entityLoad: Event<ServerEntityEventContext>
		get() = CorePlatforms.common.events.entityLoad

	@JvmStatic
	val entityUnload: Event<ServerEntityEventContext>
		get() = CorePlatforms.common.events.entityUnload
}
