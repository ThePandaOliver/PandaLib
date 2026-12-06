package dev.pandasystems.pandalib.ui.preview.engine

import java.nio.file.Files
import java.nio.file.Path

/**
 * Loads user classes from [roots] (newest compile output first, then the original class directories) before
 * asking [parent], so a fresh instance sees the latest code. Only classes for which [isReloaded] is true are loaded this way.

 * Everything else, including JDK and PandaLib classes, always comes from the parent.
 */
internal class ReloadLoader(
	internal val roots: List<Path>,
	parent: ClassLoader,
	private val isReloaded: (String) -> Boolean
) : ClassLoader(parent) {
	override fun loadClass(name: String, resolve: Boolean): Class<*> = synchronized(getClassLoadingLock(name)) {
		findLoadedClass(name) ?: loadFromRoots(name) ?: super.loadClass(name, resolve)
	}

	private fun loadFromRoots(name: String): Class<*>? {
		if (SYSTEM_PREFIXES.any(name::startsWith) || !isReloaded(name)) return null
		val relative = name.replace('.', '/') + ".class"
		val file = roots.firstNotNullOfOrNull { it.resolve(relative).takeIf(Files::isRegularFile) } ?: return null
		val bytes = Files.readAllBytes(file)
		return defineClass(name, bytes, 0, bytes.size)
	}

	private companion object {
		val SYSTEM_PREFIXES = listOf(
			"java.", "javax.", "sun.", "jdk.", "kotlin.", "kotlinx.", "net.minecraft.", "com.mojang.",
			"net.fabricmc.", "net.neoforged.", "org.slf4j.", "org.lwjgl.",
			"dev.pandasystems.pandalib.ui.", "dev.pandasystems.pandalib.core.",
			"dev.pandasystems.pandalib.networking.", "dev.pandasystems.pandalib.config."
		)
	}
}

/**
 * Stands between the preview and the application class loader and refuses the game's classes. The preview runs
 * UI code without the game, so UI code that reaches for Minecraft or a mod loader fails here, with a message that
 * says what to do instead, rather than half working.
 */
internal class GameHidingLoader(parent: ClassLoader) : ClassLoader(parent) {
	override fun loadClass(name: String, resolve: Boolean): Class<*> {
		if (GAME_PREFIXES.any(name::startsWith)) {
			throw ClassNotFoundException(
				"$name is game code, which the preview does not have.\n" +
					"Keep game access behind a view model the UI only knows as an interface, and pass a mock one."
			)
		}
		return super.loadClass(name, resolve)
	}

	private companion object {
		val GAME_PREFIXES = listOf("net.minecraft.", "com.mojang.", "net.fabricmc.", "net.neoforged.", "org.lwjgl.", "cpw.mods.", "org.spongepowered.")
	}
}
