package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ServerExplosion

data class ExplosionStartEventContext @JvmOverloads constructor(
	val level: ServerLevel,
	val explosion: ServerExplosion,
	override var isCanceled: Boolean = false,
) : Cancellable

data class ExplosionDetonateEventContext(
	val level: ServerLevel,
	val explosion: ServerExplosion,
	val affectedBlocks: MutableList<BlockPos>,
	val affectedEntities: MutableList<Entity>,
)

object ExplosionEvents {
	@JvmStatic
	val start: Event<ExplosionStartEventContext>
		get() = CorePlatforms.common.events.explosionStart

	@JvmStatic
	val detonate: Event<ExplosionDetonateEventContext>
		get() = CorePlatforms.common.events.explosionDetonate

	@JvmStatic
	fun dispatchStart(level: ServerLevel, explosion: ServerExplosion): Boolean =
		start.invoke(ExplosionStartEventContext(level, explosion)).isCanceled

	@JvmStatic
	fun dispatchDetonate(
		level: ServerLevel,
		explosion: ServerExplosion,
		affectedBlocks: MutableList<BlockPos>,
		affectedEntities: MutableList<Entity>,
	) {
		detonate.invoke(
			ExplosionDetonateEventContext(
				level = level,
				explosion = explosion,
				affectedBlocks = affectedBlocks,
				affectedEntities = affectedEntities,
			)
		)
	}
}
