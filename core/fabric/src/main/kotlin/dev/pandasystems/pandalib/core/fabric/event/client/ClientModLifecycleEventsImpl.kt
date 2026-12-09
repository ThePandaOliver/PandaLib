package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.fabric.event.FabricEventPhases
import dev.pandasystems.pandalib.core.fabric.event.ModLifecycleEventsImpl
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents as FabricClientLifecycleEvents

internal object ClientModLifecycleEventsImpl {
	private val clientSetupEvent = StickyEvent { ModSetupEventContext() }

	val clientSetup: Event<ModSetupEventContext>
		get() = clientSetupEvent

	internal fun initialize() {
		FabricEventPhases.ensurePhasesConfigured(FabricClientLifecycleEvents.CLIENT_STARTED)
		FabricClientLifecycleEvents.CLIENT_STARTED.register(
			FabricEventPhases.SETUP,
			FabricClientLifecycleEvents.ClientStarted {
				ModLifecycleEventsImpl.fireCommonSetup()
				fireClientSetup()
			}
		)
	}

	internal fun fireClientSetup() {
		clientSetupEvent.dispatchOnce(ModSetupEventContext())
	}
}
