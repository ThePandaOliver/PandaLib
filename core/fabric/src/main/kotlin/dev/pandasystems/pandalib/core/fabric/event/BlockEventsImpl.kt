package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.BlockPlaceEventContext
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.event

internal object BlockEventsImpl {
	val blockPlace: Event<BlockPlaceEventContext> = event()
}
