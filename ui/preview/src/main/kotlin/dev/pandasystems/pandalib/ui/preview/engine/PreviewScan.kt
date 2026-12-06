package dev.pandasystems.pandalib.ui.preview.engine

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.extension
import kotlin.io.path.relativeTo
import kotlin.io.path.walk

/** What was found in the compiled classes: the classes that hold `@UiPreview` functions, and where their sources are. */
internal class PreviewAnalysis(val previewClasses: Set<String>, val sourceDirs: List<Path>)

/** Finds `@UiPreview` functions in compiled classes without loading any of them. */
@OptIn(ExperimentalPathApi::class)
internal object PreviewScan {
	private const val MARKER = "dev/pandasystems/pandalib/ui/preview/UiPreview"

	fun analyze(roots: List<Path>): PreviewAnalysis {
		val classes = LinkedHashSet<String>()
		val rootsWithPreviews = LinkedHashSet<Path>()
		for (root in roots.filter { Files.isDirectory(it) }) {
			root.walk().filter { it.extension == "class" }.forEach { file ->
				// A cheap text test: the annotation's name is in the class's constant pool.
				if (String(Files.readAllBytes(file), Charsets.ISO_8859_1).contains(MARKER)) {
					classes.add(file.relativeTo(root).toString().removeSuffix(".class").replace(File.separatorChar, '.'))
					rootsWithPreviews.add(root)
				}
			}
		}
		val watched = rootsWithPreviews.ifEmpty { roots.filterNot(::isLibraryRoot) }
		return PreviewAnalysis(classes, ClassRoots.sourceDirectories(watched.toList()))
	}

	/** Roots that hold the UI library itself, not a project's own code. */
	private fun isLibraryRoot(root: Path) = Files.isDirectory(root.resolve("dev/pandasystems/pandalib/ui/dsl"))
}
