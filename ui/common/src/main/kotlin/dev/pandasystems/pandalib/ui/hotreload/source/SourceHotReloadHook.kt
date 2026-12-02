package dev.pandasystems.pandalib.ui.hotreload.source

import dev.pandasystems.pandalib.ui.hotreload.UiSourceHotReloadContext
import dev.pandasystems.pandalib.ui.hotreload.UiSourceHotReloadHook
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively

object SourceHotReload {
	private val hooks = CopyOnWriteArrayList<SourceHotReloadHook>()

	internal fun register(hook: SourceHotReloadHook) {
		hooks.addIfAbsent(hook)
	}

	internal fun unregister(hook: SourceHotReloadHook) {
		hooks.remove(hook)
	}

	@JvmStatic
	fun addSourceDirectory(path: Path) {
		for (hook in hooks) {
			hook.addSourceDirectory(path)
		}
	}

	@JvmStatic
	fun addClasspathEntry(path: Path) {
		for (hook in hooks) {
			hook.addExtraClasspathEntry(path)
		}
	}
}

class SourceHotReloadHook : UiSourceHotReloadHook {
	private val logger = System.getLogger("PandaLib-UI-SourceHotReload")
	private val extraClasspath = CopyOnWriteArrayList<Path>()
	private val closed = AtomicBoolean(false)
	private val warmupScheduled = AtomicBoolean(false)
	private val warmupLock = Any()

	@Volatile
	private var context: UiSourceHotReloadContext? = null

	@Volatile
	private var priorityClassesDir: Path? = null

	@Volatile
	private var compiler: IncrementalUiCompiler? = null

	@Volatile
	private var sourceWatcher: SourceFileWatchService? = null

	@Volatile
	private var warmupExecutor: ScheduledExecutorService? = null

	@Volatile
	private var warmupFuture: ScheduledFuture<*>? = null

	@Volatile
	private var shutdownHook: Thread? = null

	override fun initialize(context: UiSourceHotReloadContext) {
		closed.set(false)
		warmupScheduled.set(false)
		this.context = context
		val tempOut = Files.createTempDirectory("pandalib-ui-hotreload-classes")
		priorityClassesDir = tempOut
		context.addPriorityClassRoot(tempOut)

		val incrementalCompiler = IncrementalUiCompiler(
			outputClassesDir = tempOut,
			extraClasspathProvider = { extraClasspath.toList() }
		)
		compiler = incrementalCompiler

		sourceWatcher = SourceFileWatchService(debounceMs = 150L) { changedSourceFiles ->
			handleSourceFilesChanged(changedSourceFiles)
		}

		synchronized(warmupLock) {
			warmupExecutor?.shutdownNow()
			warmupExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
				Thread(runnable, "PandaLib-UI-CompilerWarmup").apply {
					isDaemon = true
				}
			}
		}

		val cleanup = Thread { cleanupTempDir() }
		runCatching { Runtime.getRuntime().addShutdownHook(cleanup) }
		shutdownHook = cleanup

		SourceHotReload.register(this)
		logger.log(System.Logger.Level.INFO, "PandaLib UI compile-on-save enabled (priority output: {0})", tempOut)
	}

	override fun registerClassRoot(classRoot: Path, entryPackage: String) {
		val inferredDirs = inferSourceDirectories(classRoot)
		for (dir in inferredDirs) {
			addSourceDirectory(dir)
		}
		scheduleWarmupOnce()
	}

	override fun addSourceDirectory(sourceDir: Path) {
		val normalized = sourceDir.toAbsolutePath().normalize()
		if (!Files.isDirectory(normalized)) return
		sourceWatcher?.addRoot(normalized)
		scheduleWarmupOnce()
		logger.log(System.Logger.Level.DEBUG, "Watching UI source directory for compile-on-save: {0}", normalized)
	}

	internal fun addExtraClasspathEntry(path: Path) {
		val normalized = path.toAbsolutePath().normalize()
		if (Files.exists(normalized)) {
			extraClasspath.addIfAbsent(normalized)
		}
	}

	private fun scheduleWarmupOnce() {
		if (closed.get() || !warmupScheduled.compareAndSet(false, true)) return
		synchronized(warmupLock) {
			if (closed.get()) return
			val executor = warmupExecutor ?: return
			warmupFuture = executor.schedule(
				{
					if (closed.get()) return@schedule
					val activeContext = context ?: return@schedule
					val activeCompiler = compiler ?: return@schedule
					val startedAt = System.nanoTime()
					runCatching {
						activeCompiler.warmUp(activeContext.getWatchClassRoots())
					}.onSuccess {
						val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
						logger.log(System.Logger.Level.DEBUG, "Warmed up PandaLib UI incremental compiler in {0} ms", elapsedMs)
					}.onFailure { err ->
						if (!closed.get()) {
							logger.log(System.Logger.Level.DEBUG, "Background UI compiler warmup skipped/failed: {0}", err.message ?: err)
						}
					}
				},
				500L,
				TimeUnit.MILLISECONDS
			)
		}
	}

	private fun handleSourceFilesChanged(changedFiles: Set<Path>) {
		val activeContext = context ?: return
		val activeCompiler = compiler ?: return
		val startedAt = System.nanoTime()
		activeContext.onCompileStarted()
		try {
			val compiledClasses = activeCompiler.compileFiles(
				files = changedFiles,
				watchClassRoots = activeContext.getWatchClassRoots(),
				excludedClasses = activeContext.getExcludedClasses()
			)
			val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
			if (compiledClasses.isNotEmpty()) {
				logger.log(
					System.Logger.Level.INFO,
					"Hot-compiled {0} source file(s) -> {1} class(es) in {2} ms",
					changedFiles.size,
					compiledClasses.size,
					elapsedMs
				)
				activeContext.onCompileError(null)
				activeContext.onCompiledClasses(compiledClasses)
			} else {
				// Nothing to reload; just let the indicator finish.
				activeContext.onCompileError(null)
			}
		} catch (t: Throwable) {
			logger.log(System.Logger.Level.WARNING, "Compile-on-save failed for $changedFiles: ${t.message}")
			activeContext.onCompileError(t)
		}
	}

	override fun shutdown() {
		closed.set(true)
		SourceHotReload.unregister(this)
		synchronized(warmupLock) {
			warmupFuture?.cancel(true)
			warmupFuture = null
			warmupExecutor?.shutdownNow()
			warmupExecutor = null
		}
		warmupScheduled.set(false)
		sourceWatcher?.close()
		sourceWatcher = null
		shutdownHook?.let { runCatching { Runtime.getRuntime().removeShutdownHook(it) } }
		shutdownHook = null
		cleanupTempDir()
		compiler = null
		context = null
	}

	@OptIn(ExperimentalPathApi::class)
	private fun cleanupTempDir() {
		val dir = priorityClassesDir ?: return
		priorityClassesDir = null
		runCatching { dir.deleteRecursively() }
	}

	internal companion object {
		fun inferSourceDirectories(classRoot: Path): List<Path> {
			val normalized = classRoot.toAbsolutePath().normalize()
			val parts = (0 until normalized.nameCount).map { normalized.getName(it).toString() }
			val discovered = LinkedHashSet<Path>()

			// Standard Gradle layout: <module>/build/classes/<lang>/<sourceSet>
			for (i in 0..(parts.size - 4)) {
				if (parts[i] == "build" && parts[i + 1] == "classes") {
					val sourceSet = parts[i + 3]
					val moduleRoot = rebuildPrefix(normalized, i)
					addIfDir(discovered, moduleRoot.resolve("src").resolve(sourceSet).resolve("kotlin"))
					addIfDir(discovered, moduleRoot.resolve("src").resolve(sourceSet).resolve("java"))
				}
			}

			// IntelliJ JPS output layout: <module>/out/<production|test>/<moduleOrSourceSet>
			for (i in 0..(parts.size - 3)) {
				if (parts[i] == "out") {
					val kind = parts[i + 1]
					val sourceSet = if (kind == "test") "test" else "main"
					val moduleRoot = rebuildPrefix(normalized, i)
					addIfDir(discovered, moduleRoot.resolve("src").resolve(sourceSet).resolve("kotlin"))
					addIfDir(discovered, moduleRoot.resolve("src").resolve(sourceSet).resolve("java"))
				}
			}

			return discovered.toList()
		}

		private fun rebuildPrefix(path: Path, count: Int): Path {
			var result = path.root
			for (i in 0 until count) {
				result = result.resolve(path.getName(i).toString())
			}
			return result
		}

		private fun addIfDir(target: MutableSet<Path>, candidate: Path) {
			if (Files.isDirectory(candidate)) {
				target.add(candidate.toAbsolutePath().normalize())
			}
		}
	}
}
