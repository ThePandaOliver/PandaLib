package dev.pandasystems.pandalib.ui.preview.engine

import java.io.Closeable
import java.io.IOException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.WatchKey
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit

/**
 * Watches source directories and reports the set of changed `.kt` files once edits have been quiet for
 * [debounceMs]. One low-priority daemon thread; it only calls [onChange] and never touches UI state.
 */
internal class SourceWatcher(
	roots: Collection<Path>,
	private val debounceMs: Long = 120L,
	private val onChange: (Set<Path>) -> Unit
) : Closeable {
	private val service = roots.first().fileSystem.newWatchService()
	private val keys = HashMap<WatchKey, Path>()
	private val pending = LinkedHashSet<Path>()

	@Volatile
	private var running = true

	private val thread = Thread(::loop, "PandaLib-UI-HotReload").apply {
		isDaemon = true
		priority = Thread.MIN_PRIORITY
	}

	init {
		roots.forEach(::registerTree)
		thread.start()
	}

	private fun registerTree(start: Path) {
		runCatching {
			Files.walkFileTree(start, object : SimpleFileVisitor<Path>() {
				override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
					try {
						keys[dir.register(service, ENTRY_CREATE, ENTRY_MODIFY)] = dir
					} catch (_: IOException) {
						// An unwatched directory only means its edits are not picked up.
					}
					return FileVisitResult.CONTINUE
				}
			})
		}
	}

	private fun loop() {
		var lastChange = 0L
		while (running) {
			try {
				service.poll(50, TimeUnit.MILLISECONDS)?.let { key ->
					val dir = keys[key]
					for (event in key.pollEvents()) {
						val name = event.context() as? Path ?: continue
						val file = dir?.resolve(name) ?: continue
						when {
							Files.isDirectory(file) -> registerTree(file)
							file.fileName.toString().endsWith(".kt") -> {
								pending.add(file)
								lastChange = System.nanoTime()
							}
						}
					}
					if (!key.reset()) keys.remove(key)
				}
				if (pending.isNotEmpty() && (System.nanoTime() - lastChange) / 1_000_000 >= debounceMs) {
					val changed = LinkedHashSet(pending)
					pending.clear()
					onChange(changed)
				}
			} catch (_: InterruptedException) {
				return
			} catch (_: ClosedWatchServiceException) {
				return
			} catch (t: Throwable) {
				System.getLogger("PandaLib-UI-HotReload").log(System.Logger.Level.WARNING, "Source watcher error", t)
			}
		}
	}

	override fun close() {
		running = false
		thread.interrupt()
		runCatching { service.close() }
	}
}
