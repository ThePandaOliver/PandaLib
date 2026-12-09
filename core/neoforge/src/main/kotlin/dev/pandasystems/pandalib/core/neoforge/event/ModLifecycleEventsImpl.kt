package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.StickyEvent
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent

internal object ModLifecycleEventsImpl {
	private val commonSetupEvent = StickyEvent { ModSetupEventContext() }

	val commonSetup: Event<ModSetupEventContext>
		get() = commonSetupEvent

	internal fun onCommonSetup(event: FMLCommonSetupEvent) {
		event.enqueueWork {
			commonSetupEvent.dispatchOnce(ModSetupEventContext(event::enqueueWork))
		}
	}
}
