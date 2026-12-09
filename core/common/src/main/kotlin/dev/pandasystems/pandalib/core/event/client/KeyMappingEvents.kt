package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.KeyMapping

fun interface KeyMappingRegistrar {
	fun register(keyMapping: KeyMapping)
}

class RegisterKeyMappingsEventContext(
	private val registrar: KeyMappingRegistrar,
) {
	fun register(keyMapping: KeyMapping) {
		registrar.register(keyMapping)
	}
}

object KeyMappingEvents {
	@JvmStatic
	val registerKeyMappings: Event<RegisterKeyMappingsEventContext>
		get() = CorePlatforms.client.events.registerKeyMappings
}
