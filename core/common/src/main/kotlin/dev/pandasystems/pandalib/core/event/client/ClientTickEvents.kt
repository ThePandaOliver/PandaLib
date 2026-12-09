package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel

data class ClientTickEventContext(val client: Minecraft)

data class ClientLevelTickEventContext(val level: ClientLevel)

object ClientTickEvents {
	@JvmStatic
	val preClientTick: Event<ClientTickEventContext>
		get() = CorePlatforms.client.events.clientTickPre

	@JvmStatic
	val postClientTick: Event<ClientTickEventContext>
		get() = CorePlatforms.client.events.clientTickPost

	@JvmStatic
	val preClientLevelTick: Event<ClientLevelTickEventContext>
		get() = CorePlatforms.client.events.clientLevelTickPre

	@JvmStatic
	val postClientLevelTick: Event<ClientLevelTickEventContext>
		get() = CorePlatforms.client.events.clientLevelTickPost
}
