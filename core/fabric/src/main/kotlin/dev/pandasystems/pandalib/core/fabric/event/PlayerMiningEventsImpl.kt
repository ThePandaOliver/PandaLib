package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerAbortMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerBreakSpeedEventContext
import dev.pandasystems.pandalib.core.event.PlayerHarvestCheckEventContext
import dev.pandasystems.pandalib.core.event.PlayerStartMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerStopMiningEventContext
import dev.pandasystems.pandalib.core.event.event
import net.fabricmc.fabric.api.event.player.AttackBlockCallback
import net.minecraft.world.InteractionResult

internal object PlayerMiningEventsImpl {
	val breakSpeed: Event<PlayerBreakSpeedEventContext> = event()
	val harvestCheck: Event<PlayerHarvestCheckEventContext> = event()

	val startMining: Event<PlayerStartMiningEventContext> = AttackBlockCallback.EVENT.bindEvent(
		createListener = { invoker ->
			AttackBlockCallback { player, world, hand, pos, direction ->
				val ctx = PlayerStartMiningEventContext(
					player = player,
					level = world,
					pos = pos,
					direction = direction,
					state = world.getBlockState(pos),
					hand = hand,
				)
				invoker(ctx)
				if (ctx.isCanceled) InteractionResult.FAIL else InteractionResult.PASS
			}
		},
		onInvoke = { ctx, invoker ->
			val result = invoker.interact(ctx.player, ctx.level, ctx.hand, ctx.pos, ctx.direction)
			if (result != InteractionResult.PASS) {
				ctx.isCanceled = true
			}
		},
	)

	val stopMining: Event<PlayerStopMiningEventContext> = event()
	val abortMining: Event<PlayerAbortMiningEventContext> = event()
}
