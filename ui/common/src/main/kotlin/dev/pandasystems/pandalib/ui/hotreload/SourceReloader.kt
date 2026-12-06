package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.ui.dev.DevReloader
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.walk

/**
 * Edit -> compile -> new [ReloadLoader]. Watches [sourceDirs], compiles the changed `.kt` files that are in
 * [packages] into a fresh output directory and reports the loader that sees them. [onResult] gets either the new loader or the error;
 * it is called on the watcher thread, so it must hand work to the render thread itself.
 */
@OptIn(ExperimentalPathApi::class)
internal class SourceReloader(
	private val roots: List<Path>,
	private val sourceDirs: List<Path>,
	private val parent: ClassLoader,
	private val packages: () -> List<String>,
	private val autoReload: () -> Boolean,
	private val onResult: (loader: ClassLoader?, error: Throwable?) -> Unit
) : DevReloader {
	private val work: Path = Files.createTempDirectory("pandalib-ui-reload")

	/** Compile outputs, newest first: a class compiled earlier is shadowed by a later compile of it. */
	private val outputs = ArrayList<Path>()
	private val watcher = SourceWatcher(sourceDirs) { files -> if (autoReload()) reload(files) }

	init {
		Runtime.getRuntime().addShutdownHook(Thread { close() })
		// Load the compiler in the background so the first real edit is not the slow one.
		Thread({
			runCatching {
				val dummy = work.resolve("Warmup.kt")
				Files.writeString(dummy, "private class PandaLibWarmup\n")
				KotlinSourceCompiler.compile(listOf(dummy), Files.createDirectory(work.resolve("warmup")), roots, roots)
			}
		}, "PandaLib-UI-Warmup").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
	}

	/** Recompiles every source file, for when an edit was missed. */
	override fun reloadAll() {
		Thread({ reload(sourceDirs.flatMap { it.walk().filter { f -> f.isRegularFile() && f.extension == "kt" }.toList() }.toSet()) },
			"PandaLib-UI-Reload").apply { isDaemon = true }.start()
	}

	@Synchronized
	private fun reload(files: Set<Path>) {
		val included = packages()
		val existing = files.filter { Files.isRegularFile(it) && ReloadPackages.includesSource(included, it) }
		if (existing.isEmpty()) return
		HotReloadStatus.begin()
		try {
			// A unique name each time: a failed compile leaves its directory behind and must not block the next one.
			val out = Files.createTempDirectory(work, "gen")
			KotlinSourceCompiler.compile(existing, out, outputs + roots, outputs + roots)
			outputs.add(0, out)
			onResult(ReloadLoader(outputs + roots, parent, included), null)
		} catch (t: Throwable) {
			onResult(null, t)
		}
	}

	override fun close() {
		watcher.close()
		runCatching { work.deleteRecursively() }
	}
}
