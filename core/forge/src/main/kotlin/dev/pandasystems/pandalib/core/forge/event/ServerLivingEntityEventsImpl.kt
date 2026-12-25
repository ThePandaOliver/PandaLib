package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.LivingAfterDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDeathEventContext
import dev.pandasystems.pandalib.core.event.LivingDeathEventContext
import dev.pandasystems.pandalib.core.event.event
import net.minecraftforge.eventbus.api.EventPriority as NeoForgeEventPriority
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.living.LivingAttackEvent
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent

internal object ServerLivingEntityEventsImpl {
	val allowDamage: Event<LivingAllowDamageEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<LivingAttackEvent, LivingAllowDamageEventContext>(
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

	val afterDamage: Event<LivingAfterDamageEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<LivingDamageEvent, LivingAfterDamageEventContext>(
		convertToCtx = { event ->
			if (event.entity.level().isClientSide()) return@bindFilteredEvent null
			LivingAfterDamageEventContext(
				entity = event.entity,
				source = event.source,
				baseDamageTaken = event.amount,
				damageTaken = event.amount,
				blocked = false,
			)
		}
	)

	val allowDeath: Event<LivingAllowDeathEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<LivingDeathEvent, LivingAllowDeathEventContext>(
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
		MinecraftForge.EVENT_BUS.addListener(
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
