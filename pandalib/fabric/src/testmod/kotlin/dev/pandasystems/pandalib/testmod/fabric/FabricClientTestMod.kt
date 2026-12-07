package dev.pandasystems.pandalib.testmod.fabric

import dev.pandasystems.pandalib.testmod.CommonClientTestMod
import net.fabricmc.api.ClientModInitializer

class FabricClientTestMod : ClientModInitializer {
	override fun onInitializeClient() {
		CommonClientTestMod.initClient()
	}
}
