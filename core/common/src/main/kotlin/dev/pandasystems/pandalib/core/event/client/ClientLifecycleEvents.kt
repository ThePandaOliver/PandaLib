package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.Minecraft

data class ClientLifecycleEventContext(val client: Minecraft)

object ClientLifecycleEvents {
	@JvmStatic
	val started: Event<ClientLifecycleEventContext>
		get() = CorePlatforms.client.events.clientStarted

	@JvmStatic
	val stopping: Event<ClientLifecycleEventContext>
		get() = CorePlatforms.client.events.clientStopping
}
