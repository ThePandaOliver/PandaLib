package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ExplosionAfterBlocksEventContext
import dev.pandasystems.pandalib.core.event.ExplosionDetonateEventContext
import dev.pandasystems.pandalib.core.event.ExplosionStartEventContext
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.server.level.ServerLevel
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.level.ExplosionEvent

internal object ExplosionEventsImpl {
	val start: Event<ExplosionStartEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<ExplosionEvent.Start, ExplosionStartEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			ExplosionStartEventContext(serverLevel, event.explosion)
		},
		afterListener = { event, ctx ->
			if (ctx.isCanceled) {
				event.isCanceled = true
			}
		}
	)

	val detonate: Event<ExplosionDetonateEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<ExplosionEvent.Detonate, ExplosionDetonateEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			ExplosionDetonateEventContext(
				level = serverLevel,
				explosion = event.explosion,
				affectedBlocks = event.affectedBlocks,
				affectedEntities = event.affectedEntities,
			)
		}
	)

	val afterBlocks: Event<ExplosionAfterBlocksEventContext> = event()
}
