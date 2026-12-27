import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.jar.Attributes
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Post-processes nested jars produced by Forge/NeoForge's `jarJar` task.
 *
 * FML treats nested jars with the same module name as versions of one library and drops the older one, even when they
 * come from different groups (e.g. `net.peanuuutz.tomlkt:tomlkt-jvm` and `dev.eav.tomlkt:tomlkt-jvm` both become
 * `tomlkt.jvm`). The breakage lands on whichever mod loses its copy.
 *
 * 1. Every library listed in [uniqueModuleNames] (as `group:artifact`) gets an `Automatic-Module-Name` derived from its
 *    coordinates, so it can only be merged with the same artifact. Any `module-info.class` is removed from those jars,
 *    because the manifest entry is ignored when a descriptor exists.
 *    Do not list artifacts that other mods ship under the *same* coordinates and packages: renaming those would load
 *    two copies of the same packages. Leave them to JarJar's version-range selection instead.
 * 2. When [stripModuleInfo] is enabled (used on Forge 1.20.1 with Kotlin for Forge 4.x, which shades `kotlin-stdlib`
 *    into `kfflib`), strips JPMS `module-info.class` descriptors from all nested jars so they load as automatic
 *    modules against KFF.
 */
abstract class PatchJarJarTask : DefaultTask() {
	@get:InputFiles
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val inputDirs: ConfigurableFileCollection

	@get:Input
	abstract val stripModuleInfo: Property<Boolean>

	@get:Input
	abstract val uniqueModuleNames: SetProperty<String>

	@get:OutputDirectory
	abstract val outputDir: DirectoryProperty

	init {
		stripModuleInfo.convention(false)
		uniqueModuleNames.convention(emptySet())
	}

	@TaskAction
	fun patch() {
		val shouldStripModuleInfo = stripModuleInfo.get()
		val renamed = uniqueModuleNames.get()
		val outRoot = outputDir.get().asFile
		if (outRoot.exists()) {
			outRoot.deleteRecursively()
		}
		outRoot.mkdirs()

		for (dir in inputDirs.files) {
			if (!dir.exists()) continue

			val moduleNames = moduleNamesByPath(dir, renamed)

			dir.walkTopDown().filter { it.isFile }.forEach { srcFile ->
				val relPath = srcFile.relativeTo(dir).invariantSeparatorsPath
				val destFile = File(outRoot, relPath)
				destFile.parentFile.mkdirs()

				val isJar = srcFile.extension.equals("jar", ignoreCase = true)
				val autoModuleName = moduleNames[relPath]
				val stripDescriptor = autoModuleName != null || shouldStripModuleInfo
				val needsRewrite = isJar && (autoModuleName != null || (shouldStripModuleInfo && hasModuleInfo(srcFile)))

				if (needsRewrite) {
					rewriteJar(srcFile, destFile, autoModuleName, stripDescriptor)
				} else {
					Files.copy(srcFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
				}
			}
		}
	}

	/** Maps a nested jar's path (as written in `metadata.json`) to the module name it should get. */
	private fun moduleNamesByPath(root: File, coordinates: Set<String>): Map<String, String> {
		if (coordinates.isEmpty()) return emptyMap()
		val metadata = File(root, "META-INF/jarjar/metadata.json")
		if (!metadata.isFile) return emptyMap()

		val result = mutableMapOf<String, String>()
		val jars = (JsonSlurper().parse(metadata) as Map<*, *>)["jars"] as? List<*> ?: return result
		for (jar in jars) {
			val entry = jar as Map<*, *>
			val identifier = entry["identifier"] as Map<*, *>
			val group = identifier["group"] as String
			val artifact = identifier["artifact"] as String
			if ("$group:$artifact" in coordinates) {
				result[entry["path"] as String] = moduleName(group, artifact)
			}
		}
		return result
	}

	private fun moduleName(group: String, artifact: String): String =
		"$group.$artifact".replace(Regex("[^A-Za-z0-9_.]"), "_")

	private fun isModuleInfo(entryName: String): Boolean =
		entryName == "module-info.class" || entryName.endsWith("/module-info.class")

	private fun hasModuleInfo(jarFile: File): Boolean =
		ZipFile(jarFile).use { zip ->
			zip.entries().asSequence().any { isModuleInfo(it.name) }
		}

	private fun rewriteJar(
		srcJar: File,
		destJar: File,
		autoModuleName: String?,
		stripDescriptor: Boolean,
	) {
		ZipFile(srcJar).use { zip ->
			ZipOutputStream(destJar.outputStream().buffered()).use { zos ->
				var wroteManifest = false
				val entries = zip.entries()
				while (entries.hasMoreElements()) {
					val entry = entries.nextElement()
					if (stripDescriptor && isModuleInfo(entry.name)) continue

					if (autoModuleName != null && entry.name.equals("META-INF/MANIFEST.MF", ignoreCase = true)) {
						val manifest = zip.getInputStream(entry).use { Manifest(it) }
						manifest.mainAttributes.putValue("Automatic-Module-Name", autoModuleName)
						val newEntry = ZipEntry(entry.name)
						if (entry.time != -1L) newEntry.time = entry.time
						zos.putNextEntry(newEntry)
						manifest.write(zos)
						zos.closeEntry()
						wroteManifest = true
						continue
					}

					val newEntry = ZipEntry(entry.name)
					if (entry.time != -1L) newEntry.time = entry.time
					zos.putNextEntry(newEntry)
					if (!entry.isDirectory) {
						zip.getInputStream(entry).use { it.copyTo(zos) }
					}
					zos.closeEntry()
				}

				if (autoModuleName != null && !wroteManifest) {
					val manifest = Manifest().apply {
						mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
						mainAttributes.putValue("Automatic-Module-Name", autoModuleName)
					}
					zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
					manifest.write(zos)
					zos.closeEntry()
				}
			}
		}
	}
}
