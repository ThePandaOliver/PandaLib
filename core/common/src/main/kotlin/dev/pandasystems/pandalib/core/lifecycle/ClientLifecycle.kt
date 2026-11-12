package dev.pandasystems.pandalib.core.lifecycle

import net.minecraft.client.Minecraft as MinecraftClient

object ClientLifecycle {
	val instance: MinecraftClient get() = MinecraftClient.getInstance()

	internal fun initialize() = Unit
}
