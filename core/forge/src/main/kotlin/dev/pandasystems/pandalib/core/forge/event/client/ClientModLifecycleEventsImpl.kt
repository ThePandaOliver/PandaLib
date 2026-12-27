package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.StickyEvent
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent

internal object ClientModLifecycleEventsImpl {
	private val clientSetupEvent = StickyEvent { ModSetupEventContext() }

	val clientSetup: Event<ModSetupEventContext>
		get() = clientSetupEvent

	internal fun onClientSetup(event: FMLClientSetupEvent) {
		event.enqueueWork {
			clientSetupEvent.dispatchOnce(ModSetupEventContext(event::enqueueWork))
		}
	}
}
