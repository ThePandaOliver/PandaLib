package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.dev.UiDevTools
import dev.pandasystems.pandalib.ui.preview.engine.ClassRoots
import dev.pandasystems.pandalib.ui.preview.engine.GameHidingLoader
import dev.pandasystems.pandalib.ui.preview.engine.KotlinSourceCompiler
import dev.pandasystems.pandalib.ui.preview.engine.PreviewScan
import dev.pandasystems.pandalib.ui.preview.engine.ReloadLoader
import dev.pandasystems.pandalib.ui.preview.engine.SourceReloader
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess

/**
 * Opens the UI preview window. It needs the class path of your mod, with Minecraft's assets in it for the font and
 * textures. The previews are the `@UiPreview` functions it finds there. The game is not running. Game code that
 * needs no running game, such as `Mth`, works; code that needs one fails with an explanation. Set
 * `-Dpandalib.ui.preview.hideGame=true` to refuse game classes outright.
 *
 * Arguments: `--preview <name>` opens that preview first. `--png <file>` draws it into a file and exits, without a window.
 */
object UiPreviewMain {
	const val HIDE_GAME_PROPERTY = "pandalib.ui.preview.hideGame"

	@JvmStatic
	fun main(args: Array<String>) {
		if (!PreviewAssets.available()) fail("Minecraft's assets are not on the class path, so there is nothing to draw with.")

		fun option(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
		val wanted = option("--preview")
		val png = option("--png")

		PreviewBootstrap.prepare()
		val roots = ClassRoots.discover()
		val analysis = PreviewScan.analyze(roots)
		// The UI always runs in a loader of its own, even before the first edit. Game classes are available to it by
		// default, so game code that needs no running game works; `-Dpandalib.ui.preview.hideGame=true` refuses them instead.
		val app = UiPreviewMain::class.java.classLoader
		val parent = if (System.getProperty(HIDE_GAME_PROPERTY).toBoolean()) GameHidingLoader(app) else app
		val session = PreviewSession(ReloadLoader(roots, parent) { true })
		val targets = findPreviews(session.loader, analysis.previewClasses)
		val initial = targets.firstOrNull { it.label == wanted || it.method == wanted } ?: targets.firstOrNull()
		if (initial == null) {
			println("No @UiPreview functions found on the class path.")
			if (png != null) exitProcess(1)
		}

		if (png != null) {
			session.select(initial)
			session.width = initial?.width?.takeIf { it > 0 } ?: 480
			session.height = initial?.height?.takeIf { it > 0 } ?: 270
			session.render(null)
			ImageIO.write(session.image, "png", java.io.File(png))
			println("Wrote $png (${initial?.label})")
			exitProcess(0)
		}

		UiDevTools.recordSourceLocations = true
		runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
		SwingUtilities.invokeLater {
			lateinit var window: PreviewWindow
			var reloader: SourceReloader? = null
			val host = object : PreviewHost {
				override val sourceDirs: List<Path> = analysis.sourceDirs
				override fun reloadAll() {
					window.reloading()
					reloader?.reloadAll()
				}
			}
			window = PreviewWindow(session, host)
			window.show(targets, initial)

			if (!KotlinSourceCompiler.isAvailable()) {
				println("kotlin-compiler-embeddable is not on the class path, so edits are not picked up.")
				return@invokeLater
			}
			if (analysis.sourceDirs.isEmpty()) {
				println("No source folders were found next to the compiled classes, so edits are not picked up.")
				return@invokeLater
			}
			reloader = SourceReloader(roots, analysis.sourceDirs, parent) { loader, error ->
				window.later {
					if (loader != null) {
						val latest = PreviewScan.analyze((loader as? ReloadLoader)?.roots ?: roots)
						session.loader = loader
						window.setTargets(findPreviews(loader, latest.previewClasses))
						println("UI preview reloaded")
						window.reloaded(null)
					} else if (error != null) {
						println("UI preview reload failed: ${error.message}")
						window.reloaded(error)
					}
				}
			}
		}
	}

	private fun fail(message: String): Nothing {
		System.err.println(message)
		exitProcess(2)
	}
}
