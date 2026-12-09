package dev.pandasystems.pandalib.core.mod.client

import net.minecraft.client.gui.screens.Screen

fun interface ModConfigScreenFactory {
	/**
	 * Creates a configuration screen for a mod given the optional [parent] screen to return to.
	 * Returning `null` indicates no configuration screen could be created.
	 */
	fun create(parent: Screen?): Screen?
}
