package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.platform.CorePlatforms

object ClientModLifecycleEvents {
	@JvmStatic
	val clientSetup: Event<ModSetupEventContext>
		get() = CorePlatforms.client.events.clientSetup
}
