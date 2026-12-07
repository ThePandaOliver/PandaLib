package dev.pandasystems.pandalib.ui.fabric

import dev.pandasystems.pandalib.ui.minecraft.MinecraftHotReload
import net.fabricmc.api.ClientModInitializer

internal class FabricUiClientInit : ClientModInitializer {
	override fun onInitializeClient() {
		MinecraftHotReload.start()
	}
}
