package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel

data class ClientLevelEventContext(
	val client: Minecraft,
	val level: ClientLevel,
)

object ClientLevelEvents {
	@JvmStatic
	val levelLoad: Event<ClientLevelEventContext>
		get() = CorePlatforms.client.events.clientLevelLoad
}
