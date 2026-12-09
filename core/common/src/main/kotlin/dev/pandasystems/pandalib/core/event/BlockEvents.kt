package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.state.BlockState

data class BlockPlaceEventContext @JvmOverloads constructor(
	val level: LevelAccessor,
	val pos: BlockPos,
	val placedState: BlockState,
	val placedAgainst: BlockState,
	val entity: Entity?,
	override var isCanceled: Boolean = false,
) : Cancellable {
	val player: Player?
		get() = entity as? Player
}

object BlockEvents {
	@JvmStatic
	val blockPlace: Event<BlockPlaceEventContext>
		get() = CorePlatforms.common.events.blockPlace

	@JvmStatic
	fun dispatchBlockPlace(
		level: LevelAccessor,
		pos: BlockPos,
		placedState: BlockState,
		placedAgainst: BlockState,
		entity: Entity?,
	): Boolean = blockPlace.invoke(
		BlockPlaceEventContext(
			level = level,
			pos = pos,
			placedState = placedState,
			placedAgainst = placedAgainst,
			entity = entity,
		)
	).isCanceled
}
