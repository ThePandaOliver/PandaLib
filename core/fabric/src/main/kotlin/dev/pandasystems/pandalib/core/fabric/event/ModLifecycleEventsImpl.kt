package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.StickyEvent
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents as FabricServerLifecycleEvents

internal object ModLifecycleEventsImpl {
	private val commonSetupEvent = StickyEvent { ModSetupEventContext() }

	val commonSetup: Event<ModSetupEventContext>
		get() = commonSetupEvent

	internal fun initialize() {
		FabricEventPhases.ensurePhasesConfigured(FabricServerLifecycleEvents.SERVER_STARTING)
		FabricServerLifecycleEvents.SERVER_STARTING.register(
			FabricEventPhases.SETUP,
			FabricServerLifecycleEvents.ServerStarting {
				fireCommonSetup()
			}
		)
	}

	internal fun fireCommonSetup() {
		commonSetupEvent.dispatchOnce(ModSetupEventContext())
	}
}
