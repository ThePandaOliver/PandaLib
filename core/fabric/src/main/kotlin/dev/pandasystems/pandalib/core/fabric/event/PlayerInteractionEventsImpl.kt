package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerAttackBlockEventContext
import dev.pandasystems.pandalib.core.event.PlayerAttackEntityEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseBlockEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseEntityEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseItemEventContext
import net.fabricmc.fabric.api.event.player.AttackBlockCallback
import net.fabricmc.fabric.api.event.player.AttackEntityCallback
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.fabric.api.event.player.UseEntityCallback
import net.fabricmc.fabric.api.event.player.UseItemCallback
import net.minecraft.world.phys.EntityHitResult

internal object PlayerInteractionEventsImpl {
	val useBlock: Event<PlayerUseBlockEventContext> = UseBlockCallback.EVENT.bindEvent(
		createListener = { subInvoker ->
			UseBlockCallback { player, level, hand, hitResult ->
				val ctx = PlayerUseBlockEventContext(player, level, hand, hitResult)
				subInvoker(ctx)
				ctx.result
			}
		},
		onInvoke = { ctx, eventInvoker ->
			ctx.result = eventInvoker.interact(ctx.player, ctx.level, ctx.hand, ctx.hitResult)
		}
	)

	val useItem: Event<PlayerUseItemEventContext> = UseItemCallback.EVENT.bindEvent(
		createListener = { subInvoker ->
			UseItemCallback { player, level, hand ->
				val ctx = PlayerUseItemEventContext(player, level, hand)
				subInvoker(ctx)
				net.minecraft.world.InteractionResultHolder(ctx.result, player.getItemInHand(hand))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			ctx.result = eventInvoker.interact(ctx.player, ctx.level, ctx.hand).result
		}
	)

	val attackBlock: Event<PlayerAttackBlockEventContext> = AttackBlockCallback.EVENT.bindEvent(
		createListener = { subInvoker ->
			AttackBlockCallback { player, level, hand, pos, direction ->
				val ctx = PlayerAttackBlockEventContext(player, level, hand, pos, direction)
				subInvoker(ctx)
				ctx.result
			}
		},
		onInvoke = { ctx, eventInvoker ->
			ctx.result = eventInvoker.interact(ctx.player, ctx.level, ctx.hand, ctx.pos, ctx.direction)
		}
	)

	val useEntity: Event<PlayerUseEntityEventContext> = UseEntityCallback.EVENT.bindEvent(
		createListener = { subInvoker ->
			UseEntityCallback { player, level, hand, entity, hitResult ->
				val ctx = PlayerUseEntityEventContext(player, level, hand, entity, hitResult)
				subInvoker(ctx)
				ctx.result
			}
		},
		onInvoke = { ctx, eventInvoker ->
			ctx.result = eventInvoker.interact(ctx.player, ctx.level, ctx.hand, ctx.target, ctx.hitResult ?: EntityHitResult(ctx.target))
		}
	)

	val attackEntity: Event<PlayerAttackEntityEventContext> = AttackEntityCallback.EVENT.bindEvent(
		createListener = { subInvoker ->
			AttackEntityCallback { player, level, hand, entity, hitResult ->
				val ctx = PlayerAttackEntityEventContext(player, level, hand, entity, hitResult)
				subInvoker(ctx)
				ctx.result
			}
		},
		onInvoke = { ctx, eventInvoker ->
			ctx.result = eventInvoker.interact(ctx.player, ctx.level, ctx.hand, ctx.target, ctx.hitResult)
		}
	)
}
