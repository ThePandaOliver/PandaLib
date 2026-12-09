package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState

data class PlayerBreakSpeedEventContext @JvmOverloads constructor(
	val player: Player,
	val level: BlockGetter,
	val pos: BlockPos?,
	val state: BlockState,
	val originalSpeed: Float,
	var newSpeed: Float = originalSpeed,
	override var isCanceled: Boolean = false,
) : Cancellable {
	val heldItem: ItemStack
		get() = player.mainHandItem

	fun multiplySpeed(multiplier: Float) {
		newSpeed *= multiplier
	}

	fun addSpeed(delta: Float) {
		newSpeed += delta
	}
}

data class PlayerHarvestCheckEventContext(
	val player: Player,
	val level: BlockGetter,
	val pos: BlockPos,
	val state: BlockState,
	var canHarvest: Boolean,
) {
	val heldItem: ItemStack
		get() = player.mainHandItem
}

data class PlayerStartMiningEventContext @JvmOverloads constructor(
	val player: Player,
	val level: Level,
	val pos: BlockPos,
	val direction: Direction,
	val state: BlockState,
	val hand: InteractionHand = InteractionHand.MAIN_HAND,
	override var isCanceled: Boolean = false,
) : Cancellable {
	val heldItem: ItemStack
		get() = player.getItemInHand(hand)
}

data class PlayerStopMiningEventContext @JvmOverloads constructor(
	val player: ServerPlayer,
	val level: ServerLevel,
	val pos: BlockPos,
	val direction: Direction,
	val state: BlockState,
	override var isCanceled: Boolean = false,
) : Cancellable {
	val heldItem: ItemStack
		get() = player.mainHandItem
}

data class PlayerAbortMiningEventContext(
	val player: ServerPlayer,
	val level: ServerLevel,
	val pos: BlockPos,
	val direction: Direction,
	val state: BlockState,
) {
	val heldItem: ItemStack
		get() = player.mainHandItem
}

object PlayerMiningEvents {
	@JvmStatic
	val breakSpeed: Event<PlayerBreakSpeedEventContext>
		get() = CorePlatforms.common.events.playerBreakSpeed

	@JvmStatic
	val harvestCheck: Event<PlayerHarvestCheckEventContext>
		get() = CorePlatforms.common.events.playerHarvestCheck

	@JvmStatic
	val startMining: Event<PlayerStartMiningEventContext>
		get() = CorePlatforms.common.events.playerStartMining

	@JvmStatic
	val stopMining: Event<PlayerStopMiningEventContext>
		get() = CorePlatforms.common.events.playerStopMining

	@JvmStatic
	val abortMining: Event<PlayerAbortMiningEventContext>
		get() = CorePlatforms.common.events.playerAbortMining

	@JvmStatic
	fun dispatchBreakSpeed(
		player: Player,
		level: BlockGetter,
		pos: BlockPos?,
		state: BlockState,
		originalSpeed: Float,
	): Float {
		val context = breakSpeed.invoke(
			PlayerBreakSpeedEventContext(
				player = player,
				level = level,
				pos = pos,
				state = state,
				originalSpeed = originalSpeed,
			)
		)
		if (context.isCanceled || context.newSpeed < 0.0f) {
			return 0.0f
		}
		return context.newSpeed
	}

	@JvmStatic
	fun dispatchHarvestCheck(
		player: Player,
		level: BlockGetter,
		pos: BlockPos,
		state: BlockState,
		canHarvest: Boolean,
	): Boolean = harvestCheck.invoke(
		PlayerHarvestCheckEventContext(
			player = player,
			level = level,
			pos = pos,
			state = state,
			canHarvest = canHarvest,
		)
	).canHarvest

	@JvmStatic
	fun dispatchStopMining(
		player: ServerPlayer,
		level: ServerLevel,
		pos: BlockPos,
		direction: Direction,
		state: BlockState,
	): Boolean = stopMining.invoke(
		PlayerStopMiningEventContext(
			player = player,
			level = level,
			pos = pos,
			direction = direction,
			state = state,
		)
	).isCanceled

	@JvmStatic
	fun dispatchAbortMining(
		player: ServerPlayer,
		level: ServerLevel,
		pos: BlockPos,
		direction: Direction,
		state: BlockState,
	) {
		abortMining.invoke(
			PlayerAbortMiningEventContext(
				player = player,
				level = level,
				pos = pos,
				direction = direction,
				state = state,
			)
		)
	}
}
