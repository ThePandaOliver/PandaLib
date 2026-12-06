package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.ui.dev.PandaDevApi
import java.lang.classfile.ClassFile
import java.lang.classfile.constantpool.ClassEntry
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.extension
import kotlin.io.path.relativeTo
import kotlin.io.path.walk

/**
 * What the preview found in the compiled classes: which `@UiPreview` functions exist, which of them stay clear of the
 * game, and which classes make up their UI.
 */
@PandaDevApi
class UiAnalysis(
	/** Classes that hold a `@UiPreview` function. */
	val previewClasses: Set<String>,
	/** Classes the previews are made of. Only these are reloaded. */
	val reloaded: Set<String>,
	/** Preview class to why it cannot be previewed: it reaches game code. */
	val violations: Map<String, String>,
	/** Source folders worth watching. */
	val sourceDirs: List<Path>
)

/**
 * The rule that keeps previewed UI free of game code. A preview is its function's class plus every class of the
 * project it reaches. If that set refers to the game (Minecraft, the loaders, LWJGL) the preview is rejected and
 * names the chain that gets there, so game access has to sit behind something the UI does not reach, such as a view
 * model interface with a mock in the preview.
 *
 * This reads the compiled classes, not the sources, so it holds whatever the imports look like. It is a guard rail
 * for structure, not a sandbox.
 */
@OptIn(ExperimentalPathApi::class)
internal object UiPurity {
	/** Extra comma separated class name prefixes that may be used even though they are game classes. */
	const val ALLOW_PROPERTY = "pandalib.ui.dev.allow"

	private const val PREVIEW_ANNOTATION = "dev/pandasystems/pandalib/ui/preview/UiPreview"

	private val gameCode = listOf("net.minecraft.", "com.mojang.", "net.fabricmc.", "net.neoforged.", "org.lwjgl.", "cpw.mods.", "org.spongepowered.")

	/** Game classes that are plain data a UI is made of. */
	private val allowedGameCode = listOf(
		"net.minecraft.network.chat.", "net.minecraft.resources.", "net.minecraft.util.", "net.minecraft.world.item.",
		"net.minecraft.world.level.ItemLike",
		"com.mojang.blaze3d.platform.cursor."
	)

	/** The UI library itself and the id helpers. Not scanned: what is inside them is the library's business. */
	private val library = listOf("dev.pandasystems.pandalib.ui.", "dev.pandasystems.pandalib.core.handles.")

	private val descriptorClass = Regex("""L([A-Za-z0-9_/$]+)[;<]""")

	fun analyze(roots: List<Path>): UiAnalysis {
		val index = ClassIndex(roots)
		val previews = previewClasses(roots)
		val violations = LinkedHashMap<String, String>()
		val reloaded = LinkedHashSet<String>()
		val used = LinkedHashSet<Path>()
		for (preview in previews) {
			val result = closure(preview, index)
			if (result.violation != null) violations[preview] = result.violation
			else {
				reloaded.addAll(result.classes)
				result.classes.mapNotNullTo(used) { index.rootOf(it) }
			}
		}
		val watched = used.ifEmpty { roots.filterNot(::isLibraryRoot) }
		return UiAnalysis(previews, reloaded, violations, ClassRoots.sourceDirectories(watched.toList()))
	}

	private class Closure(val classes: Set<String>, val violation: String?)

	private fun closure(start: String, index: ClassIndex): Closure {
		val seen = LinkedHashSet<String>()
		val cameFrom = HashMap<String, String>()
		val queue = ArrayDeque<String>().apply { add(start) }
		seen.add(start)
		while (queue.isNotEmpty()) {
			val name = queue.removeFirst()
			for (reference in index.references(name)) {
				if (reference == name || isLibrary(reference)) continue
				if (isForbidden(reference)) return Closure(seen, explain(name, reference, cameFrom))
				if (reference !in seen && index.contains(reference)) {
					seen.add(reference)
					cameFrom[reference] = name
					queue.add(reference)
				}
			}
		}
		return Closure(seen, null)
	}

	private fun explain(from: String, forbidden: String, cameFrom: Map<String, String>): String {
		val chain = generateSequence(from) { cameFrom[it] }.toList().asReversed() + forbidden
		return "This UI uses game code, so it cannot be previewed:\n" +
			chain.joinToString("\n  -> ") { if (it == forbidden) it else it.substringAfterLast('.') } +
			"\nKeep game access behind a view model the UI does not reach, and use a mock one in the preview."
	}

	fun isLibrary(name: String) = library.any(name::startsWith)

	fun isForbidden(name: String): Boolean =
		gameCode.any(name::startsWith) && allowedGameCode.none(name::startsWith) && extraAllowed().none(name::startsWith)

	private fun extraAllowed() = System.getProperty(ALLOW_PROPERTY).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

	/** Roots that hold the UI library, not a project's own code. */
	private fun isLibraryRoot(root: Path) = Files.isDirectory(root.resolve("dev/pandasystems/pandalib/ui/surface"))

	/** The classes that hold a `@UiPreview` function, found without loading anything. */
	fun previewClasses(roots: List<Path>): Set<String> {
		val marker = PREVIEW_ANNOTATION
		val found = LinkedHashSet<String>()
		for (root in roots.filter { Files.isDirectory(it) }) {
			root.walk().filter { it.extension == "class" }.forEach { file ->
				// A cheap text test first, so only likely classes are parsed.
				if (String(Files.readAllBytes(file), Charsets.ISO_8859_1).contains(marker)) {
					found.add(file.relativeTo(root).toString().removeSuffix(".class").replace(java.io.File.separatorChar, '.'))
				}
			}
		}
		return found
	}

	/** Finds class files in the roots, newest first, and lists what each one refers to. */
	private class ClassIndex(private val roots: List<Path>) {
		private val references = HashMap<String, Set<String>>()

		private fun file(name: String): Path? {
			val relative = name.replace('.', '/') + ".class"
			return roots.firstNotNullOfOrNull { it.resolve(relative).takeIf(Files::isRegularFile) }
		}

		fun contains(name: String) = file(name) != null

		fun rootOf(name: String): Path? {
			val relative = name.replace('.', '/') + ".class"
			return roots.firstOrNull { Files.isRegularFile(it.resolve(relative)) }
		}

		fun references(name: String): Set<String> = references.getOrPut(name) {
			val path = file(name) ?: return@getOrPut emptySet()
			val model = ClassFile.of().parse(Files.readAllBytes(path))
			val out = LinkedHashSet<String>()
			// Every class the code names: calls, fields, casts, supertypes. Signatures of what the code merely calls are
			// left out, so `ItemStack(Items.X)` does not count its parameter types.
			for (entry in model.constantPool()) {
				if (entry is ClassEntry) out.add(normalize(entry.asInternalName()))
			}
			// What the class itself declares: the types of its fields, parameters and results.
			model.fields().forEach { descriptorClass.findAll(it.fieldType().stringValue()).forEach { m -> out.add(m.groupValues[1].replace('/', '.')) } }
			model.methods().forEach { descriptorClass.findAll(it.methodType().stringValue()).forEach { m -> out.add(m.groupValues[1].replace('/', '.')) } }
			out
		}

		/** `a/b/C` as `a.b.C`; an array type `[La/b/C;` as its element type; primitive arrays as nothing. */
		private fun normalize(internalName: String): String {
			if (!internalName.startsWith("[")) return internalName.replace('/', '.')
			val element = internalName.trimStart('[')
			return if (element.startsWith("L") && element.endsWith(";")) element.substring(1, element.length - 1).replace('/', '.') else ""
		}
	}
}
