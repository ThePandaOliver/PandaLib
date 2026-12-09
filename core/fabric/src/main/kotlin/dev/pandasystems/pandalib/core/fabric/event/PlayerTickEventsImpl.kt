package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerTickEventContext
import dev.pandasystems.pandalib.core.event.event

internal object PlayerTickEventsImpl {
	val prePlayerTick: Event<PlayerTickEventContext> = event()
	val postPlayerTick: Event<PlayerTickEventContext> = event()
}
