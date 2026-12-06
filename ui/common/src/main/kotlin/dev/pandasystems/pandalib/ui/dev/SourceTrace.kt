package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import java.nio.file.Files
import java.nio.file.Path

/** One user-code call site that produced a UI node. */
@PandaDevApi
data class SourceFrame(
	val className: String,
	val method: String,
	val file: String,
	val line: Int
) {
	override fun toString(): String = "$file:$line"

	/** `at pkg.Class.method(File.kt:12)`; IntelliJ turns this into a link in the run console. */
	fun asStackLine(): String = "at $className.$method($file:$line)"
}

/** Where a node was created, innermost user frame first. Only recorded while dev tools need it. */
internal class SourceTrace(val frames: List<SourceFrame>) {
	val primary: SourceFrame? get() = frames.firstOrNull()

	fun describe(): String = frames.joinToString(" ← ") { it.toString() }

	companion object {
		/** Checked once per emitted node, so it is a plain volatile read when off. */
		@Volatile
		@JvmField
		var capturing: Boolean = false

		private val walker = StackWalker.getInstance()

		/** Library packages are skipped; classes directly in `...pandalib.ui` (e.g. tests) are user code. */
		private const val LIBRARY_PREFIX = "dev.pandasystems.pandalib.ui."

		/** Where the UI code starts: frames below the composition host belong to whoever is driving the UI. */
		private val hostClass = CompositionHost::class.java.name

		/** Game and loader code is never where a UI element was written. */
		private val GAME_PREFIXES = listOf("net.minecraft.", "com.mojang.", "net.neoforged.", "net.fabricmc.", "org.lwjgl.")

		/** The user code that is emitting a node, or null if only library code is (it redrew itself). */
		fun capture(): SourceTrace? = try {
			val frames = walker.walk { stream ->
				stream
					.takeWhile { !it.className.startsWith(hostClass) }
					.filter { isUserFrame(it.className) && it.fileName != null && it.lineNumber > 0 }
					.limit(4)
					.map { SourceFrame(it.className, it.methodName, it.fileName, it.lineNumber) }
					.toList()
			}
			if (frames.isEmpty()) null else SourceTrace(frames)
		} catch (_: Throwable) {
			null
		}

		private fun isUserFrame(className: String): Boolean {
			if (className.startsWith("java.") || className.startsWith("jdk.") ||
				className.startsWith("kotlin.") || className.startsWith("kotlinx.")
			) return false
			if (GAME_PREFIXES.any(className::startsWith)) return false
			if (className.startsWith(LIBRARY_PREFIX) && '.' in className.substring(LIBRARY_PREFIX.length)) return false
			return true
		}

		/** Finds the source file of [frame] under the watched modules' source directories. */
		fun resolveFile(frame: SourceFrame, sourceDirs: Collection<Path> = defaultSourceDirs()): Path? {
			val packagePath = frame.className.substringBeforeLast('.', "").replace('.', '/')
			for (dir in sourceDirs) {
				val candidate = dir.resolve(packagePath).resolve(frame.file)
				if (Files.isRegularFile(candidate)) return candidate
			}
			return null
		}

		private fun defaultSourceDirs(): List<Path> = HotReloadUi.sourceDirs
	}
}
