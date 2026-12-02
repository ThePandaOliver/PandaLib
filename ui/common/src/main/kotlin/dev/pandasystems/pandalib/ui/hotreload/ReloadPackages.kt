package dev.pandasystems.pandalib.ui.hotreload

import java.nio.file.Files
import java.nio.file.Path

/**
 * The hot reload whitelist: only sources and classes in these packages (and their subpackages) are compiled and
 * swapped. Everything else keeps running as built.
 */
internal object ReloadPackages {
	const val PROPERTY = "pandalib.ui.dev.packages"

	private val packageLine = Regex("""(?m)^\s*package\s+([^\s;/]+)""")

	/** Splits a comma, semicolon or whitespace separated package list. */
	fun parse(raw: String?): List<String> =
		raw.orEmpty().split(',', ';', ' ', '\t', '\n', '\r').map { it.trim().trimEnd('.', '*') }.filter { it.isNotEmpty() }

	/** The whitelist used when none is configured: the `ui` package next to each anchor class. */
	fun defaultFor(anchors: Collection<Class<*>>): List<String> = anchors.map {
		val own = it.name.substringBeforeLast('.', "")
		if (own == "ui" || own.endsWith(".ui")) own else if (own.isEmpty()) "ui" else "$own.ui"
	}.distinct()

	fun includesClass(packages: List<String>, className: String): Boolean =
		packages.any { className.startsWith("$it.") }

	/** Goes by the file's `package` declaration, so it does not matter which folder the file is in. */
	fun includesSource(packages: List<String>, file: Path): Boolean {
		val declared = runCatching { packageLine.find(Files.readString(file))?.groupValues?.get(1) }.getOrNull()
			?.replace("`", "") ?: return false
		return packages.any { declared == it || declared.startsWith("$it.") }
	}
}
