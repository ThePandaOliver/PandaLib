package dev.pandasystems.pandalib.ui.hotreload.source

import java.io.Closeable
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import java.nio.file.WatchEvent
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class SourceFileWatchService(
	private val debounceMs: Long = 150L,
	private val onSourceFilesChanged: (Set<Path>) -> Unit
) : Closeable {
	private val logger = System.getLogger("PandaLib-UI-SourceHotReload")
	private val closed = AtomicBoolean(false)
	private val watchService: WatchService = FileSystems.getDefault().newWatchService()
	private val registeredKeys = ConcurrentHashMap<WatchKey, Path>()
	private val registeredDirs = ConcurrentHashMap.newKeySet<Path>()
	private val watchedRoots = ConcurrentHashMap.newKeySet<Path>()
	private val fileHashes = ConcurrentHashMap<Path, String>()

	private val pendingFiles = ConcurrentHashMap.newKeySet<Path>()
	private val debounceLock = Any()
	private var pendingTask: ScheduledFuture<*>? = null

	private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
		Thread(runnable, "PandaLib-UI-SourceHotReload-Compile").apply {
			isDaemon = true
		}
	}

	private val watcherThread: Thread = Thread(::watchLoop, "PandaLib-UI-SourceHotReload-Watcher").apply {
		isDaemon = true
		start()
	}

	fun addRoot(root: Path) {
		if (closed.get()) return
		val normalized = root.toAbsolutePath().normalize()
		if (!Files.isDirectory(normalized) || !watchedRoots.add(normalized)) return
		registerTree(normalized, recordInitialHashes = true)
	}

	private fun registerTree(start: Path, recordInitialHashes: Boolean) {
		runCatching {
			Files.walkFileTree(start, object : SimpleFileVisitor<Path>() {
				override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
					if (closed.get()) return FileVisitResult.TERMINATE
					registerSingleDir(dir)
					return FileVisitResult.CONTINUE
				}

				override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
					if (recordInitialHashes && isSupportedSourceFile(file)) {
						val normalized = file.toAbsolutePath().normalize()
						computeSha256(normalized)?.let { fileHashes[normalized] = it }
					}
					return FileVisitResult.CONTINUE
				}
			})
		}.onFailure { err ->
			logger.log(System.Logger.Level.WARNING, "Failed to register source hot-reload directory tree: $start", err)
		}
	}

	private fun registerSingleDir(dir: Path) {
		val normalized = dir.toAbsolutePath().normalize()
		if (!registeredDirs.add(normalized)) return
		runCatching {
			val key = normalized.register(watchService, ENTRY_CREATE, ENTRY_MODIFY)
			registeredKeys[key] = normalized
		}.onFailure { err ->
			registeredDirs.remove(normalized)
			logger.log(System.Logger.Level.WARNING, "Failed to watch source directory: $normalized", err)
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
					logger.log(System.Logger.Level.WARNING, "Error waiting for UI source watch events", t)
				}
				continue
			}

			val dir = registeredKeys[key]
			var queuedAny = false

			if (dir != null) {
				for (event in key.pollEvents()) {
					val kind = event.kind()
					if (kind === OVERFLOW) continue

					@Suppress("UNCHECKED_CAST")
					val relative = (event as WatchEvent<Path>).context()
					val resolved = dir.resolve(relative).toAbsolutePath().normalize()
					if (kind === ENTRY_CREATE && Files.isDirectory(resolved)) {
						registerTree(resolved, recordInitialHashes = false)
						collectSourceFiles(resolved) { file ->
							if (hasContentChanged(file)) {
								pendingFiles.add(file)
								queuedAny = true
							}
						}
					} else if (isSupportedSourceFile(resolved) && Files.isRegularFile(resolved)) {
						if (hasContentChanged(resolved)) {
							pendingFiles.add(resolved)
							queuedAny = true
						}
					}
				}
			}

			if (!key.reset()) {
				registeredKeys.remove(key)?.let { registeredDirs.remove(it) }
			}

			if (queuedAny) {
				scheduleCompile()
			}
		}
	}

	private fun collectSourceFiles(dir: Path, onFile: (Path) -> Unit) {
		runCatching {
			Files.walk(dir).use { stream ->
				stream.filter { Files.isRegularFile(it) && isSupportedSourceFile(it) }
					.forEach { onFile(it.toAbsolutePath().normalize()) }
			}
		}
	}

	private fun hasContentChanged(file: Path): Boolean {
		val hash = computeSha256(file) ?: return false
		val previous = fileHashes.put(file, hash)
		return previous == null || previous != hash
	}

	private fun computeSha256(file: Path): String? {
		return runCatching {
			val bytes = Files.readAllBytes(file)
			val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
			digest.joinToString("") { "%02x".format(it) }
		}.getOrNull()
	}

	private fun scheduleCompile() {
		if (closed.get()) return
		synchronized(debounceLock) {
			pendingTask?.cancel(false)
			pendingTask = scheduler.schedule(
				{
					if (closed.get()) return@schedule
					val snapshot = LinkedHashSet<Path>()
					val iterator = pendingFiles.iterator()
					while (iterator.hasNext()) {
						val file = iterator.next()
						if (pendingFiles.remove(file) && Files.isRegularFile(file)) {
							snapshot.add(file)
						}
					}
					if (snapshot.isNotEmpty()) {
						runCatching { onSourceFilesChanged(snapshot) }.onFailure { err ->
							logger.log(System.Logger.Level.ERROR, "UI source hot-reload compile failed", err)
						}
					}
				},
				debounceMs,
				TimeUnit.MILLISECONDS
			)
		}
	}

	private fun isSupportedSourceFile(path: Path): Boolean {
		val name = path.fileName?.toString() ?: return false
		return name.endsWith(".kt") || name.endsWith(".java")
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
