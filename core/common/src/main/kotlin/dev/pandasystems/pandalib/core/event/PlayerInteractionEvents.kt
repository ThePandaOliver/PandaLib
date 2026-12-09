package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.EntityHitResult

interface InteractionEventContext : Cancellable {
	var result: InteractionResult

	override var isCanceled: Boolean
		get() = result != InteractionResult.PASS
		set(value) {
			result = if (value) {
				if (result == InteractionResult.PASS) InteractionResult.FAIL else result
			} else {
				InteractionResult.PASS
			}
		}

	fun cancel(result: InteractionResult) {
		this.result = result
	}
}

data class PlayerUseBlockEventContext @JvmOverloads constructor(
	val player: Player,
	val level: Level,
	val hand: InteractionHand,
	val hitResult: BlockHitResult,
	override var result: InteractionResult = InteractionResult.PASS,
) : InteractionEventContext {
	val pos: BlockPos
		get() = hitResult.blockPos

	val direction: Direction
		get() = hitResult.direction

	val itemStack: ItemStack
		get() = player.getItemInHand(hand)
}

data class PlayerUseItemEventContext @JvmOverloads constructor(
	val player: Player,
	val level: Level,
	val hand: InteractionHand,
	override var result: InteractionResult = InteractionResult.PASS,
) : InteractionEventContext {
	val itemStack: ItemStack
		get() = player.getItemInHand(hand)
}

data class PlayerAttackBlockEventContext @JvmOverloads constructor(
	val player: Player,
	val level: Level,
	val hand: InteractionHand,
	val pos: BlockPos,
	val direction: Direction,
	override var result: InteractionResult = InteractionResult.PASS,
) : InteractionEventContext {
	val itemStack: ItemStack
		get() = player.getItemInHand(hand)
}

data class PlayerUseEntityEventContext @JvmOverloads constructor(
	val player: Player,
	val level: Level,
	val hand: InteractionHand,
	val target: Entity,
	val hitResult: EntityHitResult?,
	override var result: InteractionResult = InteractionResult.PASS,
) : InteractionEventContext {
	val itemStack: ItemStack
		get() = player.getItemInHand(hand)
}

data class PlayerAttackEntityEventContext @JvmOverloads constructor(
	val player: Player,
	val level: Level,
	val hand: InteractionHand,
	val target: Entity,
	val hitResult: EntityHitResult?,
	override var result: InteractionResult = InteractionResult.PASS,
) : InteractionEventContext {
	val itemStack: ItemStack
		get() = player.getItemInHand(hand)
}

object PlayerInteractionEvents {
	@JvmStatic
	val useBlock: Event<PlayerUseBlockEventContext>
		get() = CorePlatforms.common.events.playerUseBlock

	@JvmStatic
	val useItem: Event<PlayerUseItemEventContext>
		get() = CorePlatforms.common.events.playerUseItem

	@JvmStatic
	val attackBlock: Event<PlayerAttackBlockEventContext>
		get() = CorePlatforms.common.events.playerAttackBlock

	@JvmStatic
	val useEntity: Event<PlayerUseEntityEventContext>
		get() = CorePlatforms.common.events.playerUseEntity

	@JvmStatic
	val attackEntity: Event<PlayerAttackEntityEventContext>
		get() = CorePlatforms.common.events.playerAttackEntity
}
