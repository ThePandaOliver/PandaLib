package dev.pandasystems.pandalib.ui.preview.engine

import java.io.File
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.Path

/**
 * Finds the compiled-class directories of the running dev environment, which are watched for changes.
 *
 * Both loaders expose them as system properties, so no platform code is needed:
 * - NeoForge (ModDevGradle): `fml.modFolders`, entries of `modid%%path`
 * - Fabric (Loom): `fabric.classPathGroups`, plus the directory entries of `java.class.path`
 * - Override / extra: `pandalib.ui.dev.classDirs`
 */
internal object ClassRoots {
	const val CLASS_DIRS_PROPERTY = "pandalib.ui.dev.classDirs"
	const val SOURCE_DIRS_PROPERTY = "pandalib.ui.dev.srcDirs"

	fun discover(anchors: Collection<Class<*>> = emptyList()): List<Path> {
		val result = LinkedHashSet<Path>()
		parsePathList(System.getProperty(CLASS_DIRS_PROPERTY)).forEach(result::add)
		parseModFolders(System.getProperty("fml.modFolders")).forEach(result::add)
		parsePathList(System.getProperty("fabric.classPathGroups")).forEach(result::add)
		parsePathList(System.getProperty("java.class.path")).forEach(result::add)
		anchors.mapNotNullTo(result) { resolveClassRoot(it) }
		return result
			.map { it.toAbsolutePath().normalize() }
			.filter { Files.isDirectory(it) && !isExternal(it) }
			.distinct()
	}

	/** Source directories: the explicit property, then the ones inferred from [classRoots]. */
	fun sourceDirectories(classRoots: Collection<Path>): List<Path> {
		val result = LinkedHashSet<Path>()
		parsePathList(System.getProperty(SOURCE_DIRS_PROPERTY))
			.map { it.toAbsolutePath().normalize() }
			.filterTo(result) { Files.isDirectory(it) }
		classRoots.flatMapTo(result) { inferSourceDirectories(it) }
		return result.toList()
	}

	/** Splits a `File.pathSeparator` list. Empty entries (Loom's group separator) are skipped. */
	fun parsePathList(raw: String?): List<Path> =
		raw.orEmpty().split(File.pathSeparatorChar)
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.mapNotNull { runCatching { Path.of(it) }.getOrNull() }

	/** Parses NeoForge's `modid%%path` list. Entries without a mod id are accepted as plain paths. */
	fun parseModFolders(raw: String?): List<Path> =
		raw.orEmpty().split(File.pathSeparatorChar)
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.mapNotNull { entry -> runCatching { Path.of(entry.substringAfter("%%")) }.getOrNull() }

	/** Maps `<module>/build/classes/<lang>/<set>` or `<module>/out/<kind>/<set>` to `<module>/src/<set>/{kotlin,java}`. */
	fun inferSourceDirectories(classRoot: Path): List<Path> {
		val normalized = classRoot.toAbsolutePath().normalize()
		val parts = (0 until normalized.nameCount).map { normalized.getName(it).toString() }
		val found = LinkedHashSet<Path>()

		fun addModule(index: Int, sourceSet: String) {
			var module = normalized.root
			for (i in 0 until index) module = module.resolve(parts[i])
			for (lang in listOf("kotlin", "java")) {
				val dir = module.resolve("src").resolve(sourceSet).resolve(lang)
				if (Files.isDirectory(dir)) found.add(dir)
			}
		}

		for (i in 0..(parts.size - 4)) {
			if (parts[i] == "build" && parts[i + 1] == "classes") addModule(i, parts[i + 3])
		}
		for (i in 0..(parts.size - 3)) {
			if (parts[i] == "out") addModule(i, if (parts[i + 1] == "test") "test" else "main")
		}
		return found.toList()
	}

	/** A `union:/C:/path#...` location (NeoForge composite mod roots) as a plain path. */
	fun fromUnionLocation(raw: String): Path? {
		val trimmed = raw.removePrefix("union:").substringBefore('#')
		val text = if (trimmed.startsWith("/") && trimmed.length > 2 && trimmed[2] == ':') trimmed.substring(1) else trimmed
		return runCatching { Path.of(text) }.getOrNull()
	}

	/** The directory a class was loaded from, handling NeoForge's `union:` composite roots. */
	fun resolveClassRoot(clazz: Class<*>): Path? {
		val resourceName = clazz.name.replace('.', '/') + ".class"
		val url = runCatching { clazz.classLoader?.getResource(resourceName) }.getOrNull() ?: return null
		val classFile: Path? = when (url.protocol) {
			"file" -> runCatching { Path.of(url.toURI()) }.getOrNull()
			"union" -> {
				// union:/C:/path/to/classes%23123!/pkg/Name.class  ->  C:/path/to/classes
				val rootText = url.toString().removePrefix("union:")
					.substringBefore('!').substringBefore("%23").substringBefore('#')
				val decoded = runCatching { URLDecoder.decode(rootText.replace("+", "%2B"), Charsets.UTF_8) }
					.getOrDefault(rootText)
				val text = if (decoded.length > 2 && decoded[0] == '/' && decoded[2] == ':') decoded.substring(1) else decoded
				runCatching { Path.of(text).resolve(resourceName) }.getOrNull()
			}
			else -> null
		}
		if (classFile == null || !Files.exists(classFile)) return null
		var root: Path? = classFile.parent
		repeat(resourceName.count { it == '/' }) { root = root?.parent }
		return root?.takeIf { Files.isDirectory(it) }?.toAbsolutePath()?.normalize()
	}

	private fun isExternal(path: Path): Boolean {
		val text = path.toString().replace('\\', '/')
		val javaHome = System.getProperty("java.home")?.replace('\\', '/')
		return "/.gradle/caches/" in text || "/.m2/" in text || (javaHome != null && text.startsWith(javaHome))
	}
}
