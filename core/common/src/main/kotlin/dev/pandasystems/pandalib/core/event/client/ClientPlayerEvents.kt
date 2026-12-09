package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer

data class ClientPlayerJoinEventContext(
	val client: Minecraft,
	val player: LocalPlayer,
)

data class ClientPlayerLeaveEventContext(
	val client: Minecraft,
	val player: LocalPlayer?,
)

object ClientPlayerEvents {
	@JvmStatic
	val playerJoin: Event<ClientPlayerJoinEventContext>
		get() = CorePlatforms.client.events.clientPlayerJoin

	@JvmStatic
	val playerLeave: Event<ClientPlayerLeaveEventContext>
		get() = CorePlatforms.client.events.clientPlayerLeave
}
