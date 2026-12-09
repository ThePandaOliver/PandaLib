package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.event.client.RegisterKeyMappingsEventContext
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper

internal object KeyMappingEventsImpl {
	private val registerKeyMappingsEvent = StickyEvent { createContext() }

	val registerKeyMappings: Event<RegisterKeyMappingsEventContext>
		get() = registerKeyMappingsEvent

	internal fun initialize() {
		registerKeyMappingsEvent.dispatchOnce(createContext())
	}

	private fun createContext(): RegisterKeyMappingsEventContext =
		RegisterKeyMappingsEventContext { keyMapping ->
			KeyMappingHelper.registerKeyMapping(keyMapping)
		}
}
