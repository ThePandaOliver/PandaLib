package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.LivingAfterDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDeathEventContext
import dev.pandasystems.pandalib.core.event.LivingDeathEventContext
import dev.pandasystems.pandalib.core.event.event
import net.neoforged.bus.api.EventPriority as NeoForgeEventPriority
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent

internal object ServerLivingEntityEventsImpl {
	val allowDamage: Event<LivingAllowDamageEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<LivingIncomingDamageEvent, LivingAllowDamageEventContext>(
		convertToCtx = { event ->
			if (event.entity.level().isClientSide()) return@bindFilteredEvent null
			LivingAllowDamageEventContext(
				entity = event.entity,
				source = event.source,
				amount = event.amount,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.isCanceled) {
				event.isCanceled = true
			}
		}
	)

	val afterDamage: Event<LivingAfterDamageEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<LivingDamageEvent.Post, LivingAfterDamageEventContext>(
		convertToCtx = { event ->
			if (event.entity.level().isClientSide()) return@bindFilteredEvent null
			LivingAfterDamageEventContext(
				entity = event.entity,
				source = event.source,
				baseDamageTaken = event.originalDamage,
				damageTaken = event.inflictedDamage,
				blocked = event.blockedDamage > 0f,
			)
		}
	)

	val allowDeath: Event<LivingAllowDeathEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<LivingDeathEvent, LivingAllowDeathEventContext>(
		convertToCtx = { event ->
			if (event.entity.level().isClientSide()) return@bindFilteredEvent null
			LivingAllowDeathEventContext(
				entity = event.entity,
				source = event.source,
			)
		},
		afterListener = { event, ctx ->
			if (ctx.isCanceled) {
				event.isCanceled = true
			}
		}
	)

	val afterDeath: Event<LivingDeathEventContext> = event<LivingDeathEventContext>().also { evt ->
		NeoForge.EVENT_BUS.addListener(
			NeoForgeEventPriority.LOWEST,
			false,
			LivingDeathEvent::class.java,
		) { event ->
			if (!event.entity.level().isClientSide()) {
				evt.invoke(LivingDeathEventContext(event.entity, event.source))
			}
		}
	}
}
