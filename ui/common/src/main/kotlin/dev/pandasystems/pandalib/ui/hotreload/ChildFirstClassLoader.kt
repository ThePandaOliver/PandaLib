package dev.pandasystems.pandalib.ui.hotreload

import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections
import java.util.Enumeration

internal class ChildFirstClassLoader(
	private val priorityRoots: List<Path>,
	private val watchRoots: List<Path>,
	parent: ClassLoader,
	private val reloadableClasses: Set<String>,
	private val reloadablePackagePrefixes: Set<String>,
	private val excludedClasses: Set<String>,
	private val excludedPackagePrefixes: Set<String>,
	/** Latest known version of every class reloaded by earlier loaders, used to carry state over. */
	private val inheritedClasses: Map<String, Class<*>> = emptyMap()
) : ClassLoader(parent) {
	private val knownClasses = java.util.concurrent.ConcurrentHashMap<String, Class<*>>(inheritedClasses)

	/** Classes this loader (and the loaders before it) defined, newest version of each. */
	fun knownClasses(): Map<String, Class<*>> = knownClasses

	private val classRoots: List<Path> = ArrayList<Path>(priorityRoots.size + watchRoots.size).apply {
		addAll(priorityRoots)
		addAll(watchRoots)
	}

	private val loadTracker = ThreadLocal<MutableSet<String>?>()

	fun <R> trackLoads(target: MutableSet<String>, block: () -> R): R {
		val previous = loadTracker.get()
		loadTracker.set(target)
		try {
			return block()
		} finally {
			loadTracker.set(previous)
		}
	}

	override fun loadClass(name: String, resolve: Boolean): Class<*> {
		val result = synchronized(getClassLoadingLock(name)) {
			val existing = findLoadedClass(name)
			if (existing != null) {
				if (resolve) resolveClass(existing)
				existing
			} else if (!isExcluded(name)) {
				val fromPriority = tryLoadFromRoots(name, priorityRoots)
				if (fromPriority != null) {
					if (resolve) resolveClass(fromPriority)
					fromPriority
				} else if (shouldReloadFromWatchRoots(name)) {
					val fromWatch = tryLoadFromRoots(name, watchRoots)
					if (fromWatch != null) {
						if (resolve) resolveClass(fromWatch)
						fromWatch
					} else {
						super.loadClass(name, resolve)
					}
				} else {
					super.loadClass(name, resolve)
				}
			} else {
				super.loadClass(name, resolve)
			}
		}

		if (result.classLoader === this) {
			loadTracker.get()?.add(name)
		}
		return result
	}

	override fun getResource(name: String): URL? {
		return findResource(name) ?: super.getResource(name)
	}

	override fun getResources(name: String): Enumeration<URL> {
		val found = ArrayList<URL>()
		for (root in classRoots) {
			val resourcePath = root.resolve(name)
			if (Files.isRegularFile(resourcePath)) {
				found.add(resourcePath.toUri().toURL())
			}
		}
		val parentResources = parent?.getResources(name)
		if (parentResources != null) {
			while (parentResources.hasMoreElements()) {
				found.add(parentResources.nextElement())
			}
		}
		return Collections.enumeration(found)
	}

	override fun findResource(name: String): URL? {
		for (root in classRoots) {
			val resourcePath = root.resolve(name)
			if (Files.isRegularFile(resourcePath)) {
				return resourcePath.toUri().toURL()
			}
		}
		return null
	}

	override fun findResources(name: String): Enumeration<URL> {
		val found = ArrayList<URL>()
		for (root in classRoots) {
			val resourcePath = root.resolve(name)
			if (Files.isRegularFile(resourcePath)) {
				found.add(resourcePath.toUri().toURL())
			}
		}
		return Collections.enumeration(found)
	}

	private fun isExcluded(name: String): Boolean {
		if (name in excludedClasses) return true
		if (excludedPackagePrefixes.any { name.startsWith(it) }) return true
		return SYSTEM_EXCLUDED_PREFIXES.any { name.startsWith(it) }
	}

	private fun shouldReloadFromWatchRoots(name: String): Boolean {
		if (name in reloadableClasses) return true
		return reloadablePackagePrefixes.any { prefix ->
			prefix.isEmpty() || name.startsWith(prefix)
		}
	}

	private fun tryLoadFromRoots(name: String, roots: List<Path>): Class<*>? {
		val relativePath = name.replace('.', '/') + ".class"
		for (root in roots) {
			val classFile = root.resolve(relativePath)
			if (Files.isRegularFile(classFile)) {
				val bytes = Files.readAllBytes(classFile)
				if (bytes.isEmpty()) return null
				val lastDot = name.lastIndexOf('.')
				if (lastDot > 0) {
					val pkgName = name.substring(0, lastDot)
					if (getDefinedPackage(pkgName) == null) {
						@Suppress("DEPRECATION")
						definePackage(pkgName, null, null, null, null, null, null, null)
					}
				}
				val defined = defineClass(name, bytes, 0, bytes.size)
				knownClasses[name] = defined
				migrateState(name, defined)
				return defined
			}
		}
		return null
	}

	/**
	 * Carries live state (Kotlin objects, static fields, UI state holders) from the previous version of
	 * [name] over to [reloaded], so reloading code does not reset what the user is looking at.
	 */
	private fun migrateState(name: String, reloaded: Class<*>) {
		val previous = inheritedClasses[name]
			?: runCatching { Class.forName(name, false, parent) }.getOrNull()
			?: return
		if (previous === reloaded) return
		runCatching {
			Class.forName(name, true, this)
			StateMigrator.migrate(previous, reloaded)
		}
	}

	companion object {
		/** Classes that are never reloaded (JDK, Minecraft, loaders and PandaLib itself). */
		fun isSystemExcluded(name: String): Boolean = SYSTEM_EXCLUDED_PREFIXES.any { name.startsWith(it) }

		private val SYSTEM_EXCLUDED_PREFIXES = listOf(
			"java.",
			"javax.",
			"sun.",
			"jdk.",
			"kotlin.",
			"kotlinx.",
			"net.minecraft.",
			"com.mojang.",
			"net.fabricmc.",
			"net.neoforged.",
			"org.slf4j.",
			"org.lwjgl.",
			"dev.pandasystems.pandalib.ui.",
			"dev.pandasystems.pandalib.core.",
			"dev.pandasystems.pandalib.networking.",
			"dev.pandasystems.pandalib.config."
		)
	}
}
