import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.jar.Attributes
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Sets `Automatic-Module-Name: dev.eav.tomlkt` on `tomlkt-jvm-*.jar` inside NeoForge's `jarJar`
 * output so it does not collide with older `net.peanuuutz.tomlkt:tomlkt-jvm` (e.g. from Fzzy Config),
 * which otherwise derives the same filename-based automatic module name `tomlkt.jvm`.
 */
abstract class PatchJarJarManifestTask : DefaultTask() {
	@get:InputFiles
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val inputDirs: ConfigurableFileCollection

	@get:OutputDirectory
	abstract val outputDir: DirectoryProperty

	@TaskAction
	fun patch() {
		val outRoot = outputDir.get().asFile
		if (outRoot.exists()) {
			outRoot.deleteRecursively()
		}
		outRoot.mkdirs()

		for (dir in inputDirs.files) {
			if (!dir.exists()) continue
			dir.walkTopDown().filter { it.isFile }.forEach { srcFile ->
				val relPath = srcFile.relativeTo(dir).invariantSeparatorsPath
				val destFile = File(outRoot, relPath)
				destFile.parentFile.mkdirs()

				val autoModuleName = automaticModuleNameFor(srcFile.name)
				if (srcFile.extension.equals("jar", ignoreCase = true) && autoModuleName != null) {
					rewriteJar(srcFile, destFile, autoModuleName)
				} else {
					Files.copy(srcFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
				}
			}
		}
	}

	private fun automaticModuleNameFor(fileName: String): String? =
		if (fileName.startsWith("tomlkt-jvm-") && fileName.endsWith(".jar")) "dev.eav.tomlkt" else null

	private fun rewriteJar(srcJar: File, destJar: File, autoModuleName: String) {
		ZipFile(srcJar).use { zip ->
			ZipOutputStream(destJar.outputStream().buffered()).use { zos ->
				var wroteManifest = false
				val entries = zip.entries()
				while (entries.hasMoreElements()) {
					val entry = entries.nextElement()
					if (entry.name.equals("META-INF/MANIFEST.MF", ignoreCase = true)) {
						val manifest = zip.getInputStream(entry).use { Manifest(it) }
						if (manifest.mainAttributes.getValue("Automatic-Module-Name") == null) {
							manifest.mainAttributes.putValue("Automatic-Module-Name", autoModuleName)
						}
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

				if (!wroteManifest) {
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
