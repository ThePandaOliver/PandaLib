package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.LivingAfterDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDeathEventContext
import dev.pandasystems.pandalib.core.event.LivingDeathEventContext
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents as FabricServerLivingEntityEvents

internal object ServerLivingEntityEventsImpl {
	val allowDamage: Event<LivingAllowDamageEventContext> = FabricServerLivingEntityEvents.ALLOW_DAMAGE.bindEvent(
		createListener = { subInvoker ->
			FabricServerLivingEntityEvents.AllowDamage { entity, source, amount ->
				val ctx = LivingAllowDamageEventContext(entity, source, amount)
				subInvoker(ctx)
				!ctx.isCanceled
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val allowed = eventInvoker.allowDamage(ctx.entity, ctx.source, ctx.amount)
			ctx.isCanceled = !allowed
		}
	)

	val afterDamage: Event<LivingAfterDamageEventContext> = FabricServerLivingEntityEvents.AFTER_DAMAGE.bindEvent(
		createListener = { subInvoker ->
			FabricServerLivingEntityEvents.AfterDamage { entity, source, baseDamageTaken, damageTaken, blocked ->
				subInvoker(
					LivingAfterDamageEventContext(
						entity = entity,
						source = source,
						baseDamageTaken = baseDamageTaken,
						damageTaken = damageTaken,
						blocked = blocked,
					)
				)
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.afterDamage(ctx.entity, ctx.source, ctx.baseDamageTaken, ctx.damageTaken, ctx.blocked)
		}
	)

	val allowDeath: Event<LivingAllowDeathEventContext> = FabricServerLivingEntityEvents.ALLOW_DEATH.bindEvent(
		createListener = { subInvoker ->
			FabricServerLivingEntityEvents.AllowDeath { entity, source, damageAmount ->
				val ctx = LivingAllowDeathEventContext(entity, source, damageAmount)
				subInvoker(ctx)
				!ctx.isCanceled
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val allowed = eventInvoker.allowDeath(ctx.entity, ctx.source, ctx.damageAmount ?: 0f)
			ctx.isCanceled = !allowed
		}
	)

	val afterDeath: Event<LivingDeathEventContext> = FabricServerLivingEntityEvents.AFTER_DEATH.bindEvent(
		createListener = { subInvoker ->
			FabricServerLivingEntityEvents.AfterDeath { entity, source ->
				subInvoker(LivingDeathEventContext(entity, source))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.afterDeath(ctx.entity, ctx.source)
		}
	)
}
