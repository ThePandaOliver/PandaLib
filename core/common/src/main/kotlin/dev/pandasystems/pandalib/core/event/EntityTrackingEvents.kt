package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity

data class EntityTrackingEventContext(
	val player: ServerPlayer,
	val target: Entity,
)

object EntityTrackingEvents {
	@JvmStatic
	val startTracking: Event<EntityTrackingEventContext>
		get() = CorePlatforms.common.events.entityStartTracking

	@JvmStatic
	val stopTracking: Event<EntityTrackingEventContext>
		get() = CorePlatforms.common.events.entityStopTracking
}
