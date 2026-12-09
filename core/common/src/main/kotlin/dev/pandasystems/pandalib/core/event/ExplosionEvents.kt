package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ServerExplosion
import net.minecraft.world.phys.Vec3
import java.util.Collections

data class ExplosionStartEventContext @JvmOverloads constructor(
	val level: ServerLevel,
	val explosion: ServerExplosion,
	override var isCanceled: Boolean = false,
) : Cancellable {
	val center: Vec3
		get() = explosion.center()

	val radius: Float
		get() = explosion.radius()
}

data class ExplosionDetonateEventContext(
	val level: ServerLevel,
	val explosion: ServerExplosion,
	val affectedBlocks: MutableList<BlockPos>,
	val affectedEntities: MutableList<Entity>,
) {
	val center: Vec3
		get() = explosion.center()

	val radius: Float
		get() = explosion.radius()
}

data class ExplosionAfterBlocksEventContext(
	val level: ServerLevel,
	val explosion: ServerExplosion,
	val affectedBlocks: List<BlockPos>,
) {
	val center: Vec3
		get() = explosion.center()

	val radius: Float
		get() = explosion.radius()
}

object ExplosionEvents {
	@JvmStatic
	val start: Event<ExplosionStartEventContext>
		get() = CorePlatforms.common.events.explosionStart

	@JvmStatic
	val detonate: Event<ExplosionDetonateEventContext>
		get() = CorePlatforms.common.events.explosionDetonate

	@JvmStatic
	val afterBlocks: Event<ExplosionAfterBlocksEventContext>
		get() = CorePlatforms.common.events.explosionAfterBlocks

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

	@JvmStatic
	fun dispatchAfterBlocks(
		level: ServerLevel,
		explosion: ServerExplosion,
		affectedBlocks: List<BlockPos>,
	) {
		afterBlocks.invoke(
			ExplosionAfterBlocksEventContext(
				level = level,
				explosion = explosion,
				affectedBlocks = Collections.unmodifiableList(affectedBlocks),
			)
		)
	}
}
