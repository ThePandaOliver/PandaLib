package dev.pandasystems.pandalib.core.mod.client

import dev.pandasystems.pandalib.core.mod.ModInfo
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen

object ModConfigScreens {
	/**
	 * Registers a configuration screen factory for [modId].
	 *
	 * On NeoForge, this also registers the factory with the target mod's container as an
	 * `IConfigScreenFactory` extension point so NeoForge's built-in Mods screen exposes it.
	 */
	@JvmStatic
	fun register(modId: String, factory: ModConfigScreenFactory) {
		CorePlatforms.client.modConfigScreens.register(modId, factory)
	}

	/**
	 * Returns `true` if a configuration screen is available for [modId], either registered
	 * through PandaLib or discovered from the underlying mod loader / ecosystem.
	 */
	@JvmStatic
	fun hasConfigScreen(modId: String): Boolean =
		CorePlatforms.client.modConfigScreens.hasConfigScreen(modId)

	/**
	 * Creates the configuration screen for [modId], or returns `null` if none is available.
	 */
	@JvmStatic
	@JvmOverloads
	fun createConfigScreen(modId: String, parent: Screen? = null): Screen? =
		CorePlatforms.client.modConfigScreens.createConfigScreen(modId, parent)

	/**
	 * Opens the configuration screen for [modId] if available, returning `true` if opened.
	 */
	@JvmStatic
	@JvmOverloads
	fun openConfigScreen(
		modId: String,
		parent: Screen? = Minecraft.getInstance().gui.screen(),
	): Boolean {
		val screen = createConfigScreen(modId, parent) ?: return false
		Minecraft.getInstance().gui.setScreen(screen)
		return true
	}

	/**
	 * Returns all mod IDs that currently have an available configuration screen.
	 */
	@JvmStatic
	fun getModIdsWithConfigScreens(): Set<String> =
		CorePlatforms.client.modConfigScreens.getRegisteredModIds()
}

val ModInfo.hasConfigScreen: Boolean
	get() = ModConfigScreens.hasConfigScreen(id)

fun ModInfo.createConfigScreen(parent: Screen? = null): Screen? =
	ModConfigScreens.createConfigScreen(id, parent)

fun ModInfo.openConfigScreen(parent: Screen? = Minecraft.getInstance().gui.screen()): Boolean =
	ModConfigScreens.openConfigScreen(id, parent)
