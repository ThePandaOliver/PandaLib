package dev.pandasystems.pandalib.core.command

import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3

interface ClientCommandSource : SharedSuggestionProvider {
	val client: Minecraft
	val player: LocalPlayer
	val level: ClientLevel
	val entity: Entity
	val position: Vec3
	val rotation: Vec2
	val isAttended: Boolean

	fun sendFeedback(message: Component)
	fun sendError(message: Component)
}
