package dev.pandasystems.pandalib.networking.forge

import net.minecraftforge.fml.common.Mod

@Mod("pandalib_networking")
internal class NeoForgeNetworkingInit {
	init {
		NeoForgePlayNetworkManager.initialize()
	}
}
