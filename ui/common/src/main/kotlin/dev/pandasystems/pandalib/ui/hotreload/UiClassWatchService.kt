package dev.pandasystems.pandalib.ui.hotreload

import java.io.Closeable
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class UiClassWatchService(
	private val debounceMs: Long = 200L,
	private val onClassesChanged: () -> Unit
) : Closeable {
	private val logger = System.getLogger("PandaLib-UI-HotReload")
	private val closed = AtomicBoolean(false)
	private val watchService: WatchService = FileSystems.getDefault().newWatchService()
	private val registeredKeys = ConcurrentHashMap<WatchKey, Path>()
	private val registeredDirs = ConcurrentHashMap.newKeySet<Path>()
	private val watchedRoots = ConcurrentHashMap.newKeySet<Path>()

	private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
		Thread(runnable, "PandaLib-UI-HotReload-Debounce").apply {
			isDaemon = true
		}
	}
	private val debounceLock = Any()
	private var pendingTask: ScheduledFuture<*>? = null

	private val watcherThread: Thread = Thread(::watchLoop, "PandaLib-UI-HotReload-Watcher").apply {
		isDaemon = true
		start()
	}

	fun addRoot(root: Path) {
		if (closed.get()) return
		val normalized = root.toAbsolutePath().normalize()
		if (!watchedRoots.add(normalized)) return
		if (Files.isDirectory(normalized)) {
			registerTree(normalized)
		}
	}

	private fun registerTree(start: Path) {
		runCatching {
			Files.walkFileTree(start, object : SimpleFileVisitor<Path>() {
				override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
					if (closed.get()) return FileVisitResult.TERMINATE
					registerSingleDir(dir)
					return FileVisitResult.CONTINUE
				}
			})
		}.onFailure { err ->
			logger.log(System.Logger.Level.WARNING, "Failed to register hot-reload directory tree: $start", err)
		}
	}

	private fun registerSingleDir(dir: Path) {
		val normalized = dir.toAbsolutePath().normalize()
		if (!registeredDirs.add(normalized)) return
		runCatching {
			val key = normalized.register(watchService, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE)
			registeredKeys[key] = normalized
		}.onFailure { err ->
			registeredDirs.remove(normalized)
			logger.log(System.Logger.Level.WARNING, "Failed to watch directory: $normalized", err)
		}
	}

	private fun watchLoop() {
		while (!closed.get()) {
			val key = try {
				watchService.take()
			} catch (_: InterruptedException) {
				break
			} catch (_: java.nio.file.ClosedWatchServiceException) {
				break
			} catch (t: Throwable) {
				if (!closed.get()) {
					logger.log(System.Logger.Level.WARNING, "Error waiting for UI class watch events", t)
				}
				continue
			}

			val dir = registeredKeys[key]
			var sawClassChange = false

			if (dir != null) {
				for (event in key.pollEvents()) {
					val kind = event.kind()
					if (kind === OVERFLOW) {
						sawClassChange = true
						continue
					}
					@Suppress("UNCHECKED_CAST")
					val relative = (event as java.nio.file.WatchEvent<Path>).context()
					val resolved = dir.resolve(relative)
					if (kind === ENTRY_CREATE && Files.isDirectory(resolved)) {
						registerTree(resolved)
					} else if (relative.toString().endsWith(".class")) {
						sawClassChange = true
					}
				}
			}

			if (!key.reset()) {
				registeredKeys.remove(key)?.let { registeredDirs.remove(it) }
			}

			if (sawClassChange) {
				scheduleReload()
			}
		}
	}

	private fun scheduleReload() {
		if (closed.get()) return
		synchronized(debounceLock) {
			pendingTask?.cancel(false)
			pendingTask = scheduler.schedule(
				{
					if (!closed.get()) {
						runCatching(onClassesChanged).onFailure { err ->
							logger.log(System.Logger.Level.ERROR, "UI hot reload callback failed", err)
						}
					}
				},
				debounceMs,
				TimeUnit.MILLISECONDS
			)
		}
	}

	override fun close() {
		if (!closed.compareAndSet(false, true)) return
		synchronized(debounceLock) {
			pendingTask?.cancel(false)
			pendingTask = null
		}
		scheduler.shutdownNow()
		runCatching { watchService.close() }
		watcherThread.interrupt()
	}
}
