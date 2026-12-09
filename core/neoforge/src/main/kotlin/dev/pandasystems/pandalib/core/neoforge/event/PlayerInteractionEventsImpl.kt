package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerAttackBlockEventContext
import dev.pandasystems.pandalib.core.event.PlayerAttackEntityEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseBlockEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseEntityEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseItemEventContext
import net.minecraft.core.Direction
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.phys.EntityHitResult
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent

internal object PlayerInteractionEventsImpl {
	val useBlock: Event<PlayerUseBlockEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.RightClickBlock, PlayerUseBlockEventContext>(
		convertToCtx = { event ->
			PlayerUseBlockEventContext(
				player = event.entity,
				level = event.level,
				hand = event.hand,
				hitResult = event.hitVec,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.result != InteractionResult.PASS) {
				event.cancellationResult = ctx.result
				event.isCanceled = true
			}
		}
	)

	val useItem: Event<PlayerUseItemEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.RightClickItem, PlayerUseItemEventContext>(
		convertToCtx = { event ->
			PlayerUseItemEventContext(
				player = event.entity,
				level = event.level,
				hand = event.hand,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.result != InteractionResult.PASS) {
				event.cancellationResult = ctx.result
				event.isCanceled = true
			}
		}
	)

	val attackBlock: Event<PlayerAttackBlockEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.LeftClickBlock, PlayerAttackBlockEventContext>(
		convertToCtx = { event ->
			if (event.action != PlayerInteractEvent.LeftClickBlock.Action.START) {
				return@bindFilteredEvent null
			}
			PlayerAttackBlockEventContext(
				player = event.entity,
				level = event.level,
				hand = event.hand,
				pos = event.pos,
				direction = event.face ?: Direction.UP,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.isCanceled) {
				event.isCanceled = true
			}
		}
	)

	val useEntity: Event<PlayerUseEntityEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.EntityInteract, PlayerUseEntityEventContext>(
		convertToCtx = { event ->
			PlayerUseEntityEventContext(
				player = event.entity,
				level = event.level,
				hand = event.hand,
				target = event.target,
				hitResult = EntityHitResult(event.target, event.target.position().add(event.location)),
			)
		},
		afterListener = { event, ctx ->
			if (ctx.result != InteractionResult.PASS) {
				event.cancellationResult = ctx.result
				event.isCanceled = true
			}
		}
	)

	val attackEntity: Event<PlayerAttackEntityEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<AttackEntityEvent, PlayerAttackEntityEventContext>(
		convertToCtx = { event ->
			PlayerAttackEntityEventContext(
				player = event.entity,
				level = event.entity.level(),
				hand = InteractionHand.MAIN_HAND,
				target = event.target,
				hitResult = null,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.isCanceled) {
				event.isCanceled = true
			}
		}
	)
}
