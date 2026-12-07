package dev.pandasystems.pandalib.ui.inspector.overlay

import dev.pandasystems.pandalib.ui.inspector.SourceLocation
import dev.pandasystems.pandalib.ui.inspector.packageHashOf
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

/** Finds the file of a [SourceLocation] and opens it in IntelliJ through the IDE's local server. */
object SourceNavigation {
	/** Set by the Gradle plugin. Without it, the Gradle project around the game directory is searched. */
	private const val SOURCES = "pandalib.inspector.sources"

	/** IntelliJ's server takes the first free port from here. */
	private val ports = 63342..63344

	private val packageLine = Regex("""^\s*package\s+([\w.`]+)""")
	private val skipped = setOf("build", ".gradle", ".git", ".idea", ".runs", "run", "out", "node_modules")

	fun defaultRoots(): List<File> {
		val configured = System.getProperty(SOURCES, "").split(File.pathSeparator).filter { it.isNotBlank() }.map(::File)
		if (configured.isNotEmpty()) return configured
		// Included builds have settings files too, so the outermost one is the project
		val project = generateSequence(File("").absoluteFile) { it.parentFile }
			.lastOrNull { File(it, "settings.gradle.kts").isFile || File(it, "settings.gradle").isFile }
		return listOfNotNull(project)
	}

	/** The file with the location's name whose package matches. */
	fun find(location: SourceLocation, roots: List<File>): File? = roots.asSequence()
		.flatMap { root -> root.walkTopDown().onEnter { it == root || it.name !in skipped } }
		.filter { it.name == location.fileName && it.isFile }
		.firstOrNull { file ->
			if (location.packageHash == null) return@firstOrNull true
			val declared = file.useLines { lines -> lines.firstNotNullOfOrNull { packageLine.find(it) } }
			val name = declared?.groupValues?.get(1)?.replace("`", "") ?: ""
			packageHashOf(name) == location.packageHash
		}

	fun url(file: File, line: Int, port: Int): URI =
		URI("http", null, "localhost", port, "/api/file/${file.absolutePath.replace('\\', '/')}:$line", null, null)

	/** Asks a running IntelliJ to show the line. Blocks, so keep it off the render thread. Returns what happened. */
	fun open(location: SourceLocation, roots: List<File> = defaultRoots()): String {
		val file = find(location, roots) ?: return "${location.fileName} was not found"
		for (port in ports) {
			val status = runCatching {
				val connection = url(file, location.line, port).toURL().openConnection() as HttpURLConnection
				connection.connectTimeout = 500
				connection.readTimeout = 3000
				connection.responseCode.also { connection.disconnect() }
			}.getOrNull() ?: continue
			if (status in 200..299) return "Opened $location"
			return "IntelliJ answered $status. See \"unsigned requests\" in its Debugger settings."
		}
		return "IntelliJ is not running"
	}
}
