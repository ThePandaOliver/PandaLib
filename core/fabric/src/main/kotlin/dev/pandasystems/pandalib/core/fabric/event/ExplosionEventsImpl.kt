package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ExplosionAfterBlocksEventContext
import dev.pandasystems.pandalib.core.event.ExplosionDetonateEventContext
import dev.pandasystems.pandalib.core.event.ExplosionStartEventContext
import dev.pandasystems.pandalib.core.event.event

internal object ExplosionEventsImpl {
	val start: Event<ExplosionStartEventContext> = event()
	val detonate: Event<ExplosionDetonateEventContext> = event()
	val afterBlocks: Event<ExplosionAfterBlocksEventContext> = event()
}
