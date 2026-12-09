package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.RegisterEntityAttributesEventContext
import dev.pandasystems.pandalib.core.event.event
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent

internal object EntityAttributeEventsImpl {
	val registerAttributes: Event<RegisterEntityAttributesEventContext> = event()

	internal fun onEntityAttributeCreation(event: EntityAttributeCreationEvent) {
		registerAttributes.invoke(
			RegisterEntityAttributesEventContext { type, attributes ->
				event.put(type, attributes)
			}
		)
	}
}
