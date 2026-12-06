package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.dev.DevReloader
import dev.pandasystems.pandalib.ui.dev.UiDevApi
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess

/**
 * Opens the UI preview window. It needs the class path of your mod, with Minecraft's assets. The previews are the
 * `@UiPreview` functions it finds there; the UI they are made of must not use game code.
 *
 * Arguments: `--preview <name>` opens that preview first. `--png <file>` draws it into a file and exits, without a window.
 */
object UiPreviewMain {
	@JvmStatic
	fun main(args: Array<String>) {
		if (!PreviewAssets.available()) fail("Minecraft's assets are not on the class path, so there is nothing to draw with.")

		fun option(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
		val wanted = option("--preview")
		val png = option("--png")

		PreviewBootstrap.prepare()
		val parent = UiPreviewMain::class.java.classLoader
		val roots = UiDevApi.classRoots()
		val analysis = UiDevApi.analyze(roots)
		val session = PreviewSession(parent)
		session.violations = analysis.violations
		val targets = findPreviews(parent, analysis.previewClasses)
		val initial = targets.firstOrNull { it.label == wanted || it.method == wanted } ?: targets.firstOrNull()
		if (initial == null) {
			println("No @UiPreview functions found on the class path.")
			if (png != null) exitProcess(1)
		}
		analysis.violations.values.forEach { println(it) }

		if (png != null) {
			session.select(initial)
			session.width = initial?.width?.takeIf { it > 0 } ?: 480
			session.height = initial?.height?.takeIf { it > 0 } ?: 270
			session.render(null)
			ImageIO.write(session.image, "png", java.io.File(png))
			println("Wrote $png (${initial?.label})")
			exitProcess(0)
		}

		UiDevApi.recordSourceLocations = true
		runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
		SwingUtilities.invokeLater {
			lateinit var window: PreviewWindow
			var reloader: DevReloader? = null
			val host = object : PreviewHost {
				override val sourceDirs: List<Path> = analysis.sourceDirs
				override fun reloadAll() {
					window.reloading()
					reloader?.reloadAll()
				}
			}
			window = PreviewWindow(session, host)
			window.show(targets, initial)

			if (!UiDevApi.isCompilerAvailable()) {
				println("kotlin-compiler-embeddable is not on the class path, so edits are not picked up.")
				return@invokeLater
			}
			if (analysis.sourceDirs.isEmpty()) {
				println("No source folders were found next to the compiled classes, so edits are not picked up.")
				return@invokeLater
			}
			reloader = UiDevApi.startReloader(roots, analysis.sourceDirs, parent) { loader, error ->
				window.later {
					if (loader != null) {
						val latest = UiDevApi.analyze(UiDevApi.loaderRoots(loader) ?: roots)
						session.loader = loader
						session.violations = latest.violations
						window.setTargets(findPreviews(loader, latest.previewClasses))
						println("UI preview reloaded")
						latest.violations.values.forEach { println(it) }
						window.reloaded(null)
					} else if (error != null) {
						println("UI preview reload failed: ${error.message}")
						window.reloaded(error)
					}
					UiDevApi.reloadFinished(error)
				}
			}
		}
	}

	private fun fail(message: String): Nothing {
		System.err.println(message)
		exitProcess(2)
	}
}
