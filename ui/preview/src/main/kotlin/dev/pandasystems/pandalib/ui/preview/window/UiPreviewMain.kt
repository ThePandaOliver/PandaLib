package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.dev.DevReloader
import dev.pandasystems.pandalib.ui.dev.UiDevApi
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess

/**
 * Opens the UI preview window. It needs the class path of your mod (with Minecraft's assets) and the packages to
 * look in: `-Dpandalib.ui.dev.packages=com.example.mymod.ui`.
 *
 * Arguments: `--preview <name>` opens that preview first. `--png <file>` draws it into a file and exits, without a window.
 */
object UiPreviewMain {
	@JvmStatic
	fun main(args: Array<String>) {
		val packages = UiDevApi.parsePackages(System.getProperty(UiDevApi.PACKAGES_PROPERTY))
		if (packages.isEmpty()) fail("Set -D${UiDevApi.PACKAGES_PROPERTY}=<package> to the package(s) holding your @UiPreview functions.")
		if (!PreviewAssets.available()) fail("Minecraft's assets are not on the class path, so there is nothing to draw with.")

		fun option(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
		val wanted = option("--preview")
		val png = option("--png")

		PreviewBootstrap.prepare()
		val parent = UiPreviewMain::class.java.classLoader
		val roots = UiDevApi.classRoots()
		val sources = UiDevApi.sourceDirectories(roots)
		val session = PreviewSession(parent)
		val targets = findPreviews(parent, roots, packages)
		val initial = targets.firstOrNull { it.label == wanted || it.method == wanted } ?: targets.firstOrNull()
		if (initial == null) {
			println("No @UiPreview functions found in: ${packages.joinToString()}")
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

		UiDevApi.recordSourceLocations = true
		runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
		SwingUtilities.invokeLater {
			lateinit var window: PreviewWindow
			var reloader: DevReloader? = null
			val host = object : PreviewHost {
				override val sourceDirs: List<Path> = sources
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
			reloader = UiDevApi.startReloader(roots, sources, parent, packages) { loader, error ->
				window.later {
					if (loader != null) {
						session.loader = loader
						window.setTargets(findPreviews(loader, UiDevApi.loaderRoots(loader) ?: roots, packages))
						println("UI preview reloaded")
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
