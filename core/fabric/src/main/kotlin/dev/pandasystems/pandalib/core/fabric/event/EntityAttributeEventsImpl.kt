package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.RegisterEntityAttributesEventContext
import dev.pandasystems.pandalib.core.event.StickyEvent
import net.fabricmc.fabric.api.`object`.builder.v1.entity.FabricDefaultAttributeRegistry

internal object EntityAttributeEventsImpl {
	private val registerAttributesEvent = StickyEvent { createContext() }

	val registerAttributes: Event<RegisterEntityAttributesEventContext>
		get() = registerAttributesEvent

	internal fun initialize() {
		registerAttributesEvent.dispatchOnce(createContext())
	}

	private fun createContext(): RegisterEntityAttributesEventContext =
		RegisterEntityAttributesEventContext { type, attributes ->
			FabricDefaultAttributeRegistry.register(type, attributes)
		}
}
