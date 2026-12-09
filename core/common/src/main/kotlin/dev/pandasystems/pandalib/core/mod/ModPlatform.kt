package dev.pandasystems.pandalib.core.mod

import dev.pandasystems.pandalib.core.mod.client.ModConfigScreenFactory
import net.minecraft.client.gui.screens.Screen

interface ModPlatform {
	val mods: Collection<ModInfo>

	fun getMod(modId: String): ModInfo?

	fun isLoaded(modId: String): Boolean = getMod(modId) != null
}

interface ModConfigScreenPlatform {
	fun register(modId: String, factory: ModConfigScreenFactory)

	fun hasConfigScreen(modId: String): Boolean

	fun createConfigScreen(modId: String, parent: Screen?): Screen?

	fun getRegisteredModIds(): Set<String>
}
