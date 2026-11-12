package dev.pandasystems.pandalib.testmod.neoforge

import dev.pandasystems.pandalib.testmod.CommonClientTestMod
import net.neoforged.api.distmarker.Dist
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.client.event.ClientTickEvent
import net.neoforged.neoforge.common.NeoForge

@Mod(value = "pandalib_test", dist = [Dist.CLIENT])
class NeoForgeClientTestMod {
	init {
		CommonClientTestMod.initClient()

		NeoForge.EVENT_BUS.addListener<ClientTickEvent.Post> {
			CommonClientTestMod.consumePendingOpenUiShowcase()
		}
	}
}
