package dev.pandasystems.pandalib.ui.dev

/** Which classes belong to the game or a mod loader, as far as the dev tools care. */
internal object GameClasses {
	private val prefixes = listOf("net.minecraft.", "com.mojang.", "net.neoforged.", "net.fabricmc.", "org.lwjgl.", "cpw.mods.", "org.spongepowered.")

	fun isGame(className: String) = prefixes.any(className::startsWith)
}
