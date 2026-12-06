package dev.pandasystems.pandalib.ui.preview.engine

import dev.pandasystems.pandalib.ui.dev.SourceFrame
import dev.pandasystems.pandalib.ui.render.UiPlatform
import java.nio.file.Files
import java.nio.file.Path
import kotlin.streams.asSequence

/**
 * Opens a source location in the IDE by running a command.
 *
 * By default that is the launcher of the running IntelliJ IDEA (`idea64 --line <n> <file>`), which hands the file to
 * the open IDE. Set `-Dpandalib.ui.dev.editor` to use something else, with `{file}` and `{line}` as placeholders,
 * for example `"C:/Program Files/Microsoft VS Code/bin/code.cmd" -g {file}:{line}`. The location is always copied
 * to the clipboard and logged, whether or not an editor could be started.
 */
internal object IdeBridge {
	const val EDITOR_PROPERTY = "pandalib.ui.dev.editor"

	private val logger = System.getLogger("PandaLib-UI-Dev")
	private val ideaLaunchers = setOf("idea64.exe", "idea.exe", "idea")
	private val argument = Regex("""(?:[^\s"]|"[^"]*")+""")

	/** Copies the location, logs a clickable stack line, and (unless [copyOnly]) opens it in the editor. */
	fun open(frame: SourceFrame, sourceDirs: Collection<Path>, copyOnly: Boolean = false) {
		val file = resolveFile(frame, sourceDirs)
		val location = "${file ?: frame.file}:${frame.line}"
		copyToClipboard(location)
		logger.log(System.Logger.Level.INFO, "UI source: {0}", frame.asStackLine())
		if (copyOnly || file == null) return
		// Finding and starting a process takes a moment, so it stays off the render thread.
		Thread({ launch(file, frame.line) }, "PandaLib-UI-IdeBridge").apply { isDaemon = true }.start()
	}

	fun copyToClipboard(text: String) {
		runCatching { UiPlatform.clipboard.setText(text) }
	}

	/** Finds the source file of [frame] under the watched source folders. */
	fun resolveFile(frame: SourceFrame, sourceDirs: Collection<Path>): Path? {
		val packagePath = frame.className.substringBeforeLast('.', "").replace('.', '/')
		for (dir in sourceDirs) {
			val candidate = dir.resolve(packagePath).resolve(frame.file)
			if (Files.isRegularFile(candidate)) return candidate
		}
		return null
	}

	/** The command that opens [file] at [line]: the [template] if there is one, else [idea]. Null if neither. */
	fun editorCommand(template: String?, idea: String?, file: String, line: Int): List<String>? {
		if (!template.isNullOrBlank()) {
			// Split before filling in the placeholders, so a path with spaces stays one argument.
			return argument.findAll(template)
				.map { it.value.replace("\"", "").replace("{line}", line.toString()).replace("{file}", file) }
				.toList()
		}
		return idea?.let { listOf(it, "--line", line.toString(), file) }
	}

	fun runningIdea(): String? = runCatching {
		ProcessHandle.allProcesses().use { processes ->
			processes.asSequence()
				.mapNotNull { it.info().command().orElse(null) }
				.firstOrNull { Path.of(it).fileName.toString().lowercase() in ideaLaunchers }
		}
	}.getOrNull()

	private fun launch(file: Path, line: Int) {
		val template = System.getProperty(EDITOR_PROPERTY)
		val idea = if (template.isNullOrBlank()) runningIdea() else null
		val command = editorCommand(template, idea, file.toAbsolutePath().toString(), line)
		if (command == null) {
			logger.log(System.Logger.Level.INFO, "No running IntelliJ IDEA found (set -D$EDITOR_PROPERTY to use another editor). The location was copied to the clipboard.")
			return
		}
		runCatching {
			ProcessBuilder(command)
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.DISCARD)
				.start()
		}.onFailure {
			logger.log(System.Logger.Level.WARNING, "Could not start the editor (${it.message}). The location was copied to the clipboard.")
		}
	}
}
