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
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Strips JPMS `module-info.class` descriptors from nested jars produced by Forge's `jarJar` task.
 *
 * Kotlin for Forge 4.x shades `kotlin-stdlib` into `kfflib` rather than exposing a JPMS module
 * named `kotlin.stdlib`. Nested libraries such as `kotlinx-datetime-jvm` and `kotlinx-io-*-jvm`
 * declare `requires kotlin.stdlib;` in `META-INF/versions/9/module-info.class`, which causes
 * ModLauncher 10's `ModuleLayerHandler` to fail with `FindException: Module kotlin.stdlib not found`.
 * Removing `module-info.class` turns them into automatic modules that read KFF's classes cleanly.
 */
abstract class StripJarJarModuleInfoTask : DefaultTask() {
	@get:InputFiles
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val inputDirs: ConfigurableFileCollection

	@get:OutputDirectory
	abstract val outputDir: DirectoryProperty

	@TaskAction
	fun strip() {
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

				if (srcFile.extension.equals("jar", ignoreCase = true) && hasModuleInfo(srcFile)) {
					rewriteWithoutModuleInfo(srcFile, destFile)
				} else {
					Files.copy(srcFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
				}
			}
		}
	}

	private fun isModuleInfo(entryName: String): Boolean =
		entryName == "module-info.class" || entryName.endsWith("/module-info.class")

	private fun hasModuleInfo(jarFile: File): Boolean =
		ZipFile(jarFile).use { zip ->
			zip.entries().asSequence().any { isModuleInfo(it.name) }
		}

	private fun rewriteWithoutModuleInfo(srcJar: File, destJar: File) {
		ZipFile(srcJar).use { zip ->
			ZipOutputStream(destJar.outputStream().buffered()).use { zos ->
				val entries = zip.entries()
				while (entries.hasMoreElements()) {
					val entry = entries.nextElement()
					if (isModuleInfo(entry.name)) continue
					val newEntry = ZipEntry(entry.name)
					if (entry.time != -1L) newEntry.time = entry.time
					zos.putNextEntry(newEntry)
					if (!entry.isDirectory) {
						zip.getInputStream(entry).use { it.copyTo(zos) }
					}
					zos.closeEntry()
				}
			}
		}
	}
}
