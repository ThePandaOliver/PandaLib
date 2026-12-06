package dev.pandasystems.pandalib.ui.hotreload

import java.nio.file.Files
import java.nio.file.Path

/**
 * Loads user classes from [roots] (newest compile output first, then the original class directories) before
 * asking [parent], so a fresh instance sees the latest code. Only classes in [packages] are loaded this way.
 * Everything else, including JDK, Minecraft, loader and PandaLib classes, always comes from the parent.
 */
internal class ReloadLoader(
	internal val roots: List<Path>,
	parent: ClassLoader,
	private val packages: List<String>
) : ClassLoader(parent) {
	override fun loadClass(name: String, resolve: Boolean): Class<*> = synchronized(getClassLoadingLock(name)) {
		findLoadedClass(name) ?: loadFromRoots(name) ?: super.loadClass(name, resolve)
	}

	private fun loadFromRoots(name: String): Class<*>? {
		if (SYSTEM_PREFIXES.any(name::startsWith) || !ReloadPackages.includesClass(packages, name)) return null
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
