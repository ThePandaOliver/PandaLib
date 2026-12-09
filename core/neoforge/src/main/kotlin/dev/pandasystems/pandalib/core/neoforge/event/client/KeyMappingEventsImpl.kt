package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.RegisterKeyMappingsEventContext
import dev.pandasystems.pandalib.core.event.event
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent

internal object KeyMappingEventsImpl {
	val registerKeyMappings: Event<RegisterKeyMappingsEventContext> = event()

	internal fun onRegisterKeyMappings(event: RegisterKeyMappingsEvent) {
		registerKeyMappings.invoke(
			RegisterKeyMappingsEventContext { keyMapping ->
				event.register(keyMapping)
			}
		)
	}
}
