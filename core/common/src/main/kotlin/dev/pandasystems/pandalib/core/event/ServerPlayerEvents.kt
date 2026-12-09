package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState

data class ServerPlayerConnectionEventContext(val player: Player)

data class ServerPlayerCloneEventContext(
	val original: ServerPlayer,
	val player: ServerPlayer,
	val alive: Boolean,
) {
	val wasDeath: Boolean
		get() = !alive
}

data class ServerPlayerChangeDimensionEventContext(
	val player: ServerPlayer,
	val from: ResourceKey<Level>,
	val to: ResourceKey<Level>,
)

sealed interface ServerPlayerRespawnEventContext {
	val player: Player

	val fabric: ServerPlayerRespawnEventContextFabric?
		get() = this as? ServerPlayerRespawnEventContextFabric
	val forge: ServerPlayerRespawnEventContextForge?
		get() = this as? ServerPlayerRespawnEventContextForge
}

data class ServerPlayerRespawnEventContextFabric(
	override val player: Player,
	val oldPlayer: Player,
	val alive: Boolean,
) : ServerPlayerRespawnEventContext

data class ServerPlayerRespawnEventContextForge(
	override val player: Player,
) : ServerPlayerRespawnEventContext

data class ServerPlayerBlockBreakEventContext(
	val level: LevelAccessor,
	val player: Player,
	val pos: BlockPos,
	val blockState: BlockState,
	val blockEntity: BlockEntity?,
	override var isCanceled: Boolean = false,
) : Cancellable

object ServerPlayerEvents {
	@JvmStatic
	val playerServerJoin: Event<ServerPlayerConnectionEventContext>
		get() = CorePlatforms.common.events.playerServerJoin

	@JvmStatic
	val playerServerLeave: Event<ServerPlayerConnectionEventContext>
		get() = CorePlatforms.common.events.playerServerLeave

	@JvmStatic
	val playerClone: Event<ServerPlayerCloneEventContext>
		get() = CorePlatforms.common.events.playerServerClone

	@JvmStatic
	val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext>
		get() = CorePlatforms.common.events.playerServerAfterRespawn

	@JvmStatic
	val playerChangeDimension: Event<ServerPlayerChangeDimensionEventContext>
		get() = CorePlatforms.common.events.playerServerChangeDimension

	@JvmStatic
	val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext>
		get() = CorePlatforms.common.events.playerBlockBreakBefore

	@JvmStatic
	val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext>
		get() = CorePlatforms.common.events.playerBlockBreakAfter

	@JvmStatic
	val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext>
		get() = CorePlatforms.common.events.playerBlockBreakCanceled

	@JvmStatic
	fun dispatchBlockBreakBefore(
		level: LevelAccessor,
		player: Player,
		pos: BlockPos,
		blockState: BlockState,
		blockEntity: BlockEntity?,
	): Boolean = playerBlockBreakBefore.invoke(
		ServerPlayerBlockBreakEventContext(level, player, pos, blockState, blockEntity, false)
	).isCanceled

	@JvmStatic
	fun dispatchBlockBreakAfter(
		level: LevelAccessor,
		player: Player,
		pos: BlockPos,
		blockState: BlockState,
		blockEntity: BlockEntity?,
	) {
		playerBlockBreakAfter.invoke(
			ServerPlayerBlockBreakEventContext(level, player, pos, blockState, blockEntity, false)
		)
	}

	@JvmStatic
	fun dispatchBlockBreakCanceled(
		level: LevelAccessor,
		player: Player,
		pos: BlockPos,
		blockState: BlockState,
		blockEntity: BlockEntity?,
	) {
		playerBlockBreakCanceled.invoke(
			ServerPlayerBlockBreakEventContext(level, player, pos, blockState, blockEntity, false)
		)
	}
}

