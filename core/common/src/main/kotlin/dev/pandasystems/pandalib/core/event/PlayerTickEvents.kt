package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level

data class PlayerTickEventContext(val player: Player) {
	val level: Level
		get() = player.level()

	val isClientSide: Boolean
		get() = player.level().isClientSide()
}

object PlayerTickEvents {
	@JvmStatic
	val prePlayerTick: Event<PlayerTickEventContext>
		get() = CorePlatforms.common.events.playerTickPre

	@JvmStatic
	val postPlayerTick: Event<PlayerTickEventContext>
		get() = CorePlatforms.common.events.playerTickPost

	@JvmStatic
	fun dispatchPrePlayerTick(player: Player) {
		prePlayerTick.invoke(PlayerTickEventContext(player))
	}

	@JvmStatic
	fun dispatchPostPlayerTick(player: Player) {
		postPlayerTick.invoke(PlayerTickEventContext(player))
	}
}
