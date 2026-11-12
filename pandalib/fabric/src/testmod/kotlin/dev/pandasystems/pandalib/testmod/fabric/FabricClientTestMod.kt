package dev.pandasystems.pandalib.testmod.fabric

import dev.pandasystems.pandalib.testmod.CommonClientTestMod
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents

class FabricClientTestMod : ClientModInitializer {
	override fun onInitializeClient() {
		CommonClientTestMod.initClient()

		ClientTickEvents.END_CLIENT_TICK.register {
			CommonClientTestMod.consumePendingOpenUiShowcase()
		}
	}
}
