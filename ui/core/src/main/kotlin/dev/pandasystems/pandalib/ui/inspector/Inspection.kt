@file:OptIn(ComposeToolingApi::class)

package dev.pandasystems.pandalib.ui.inspector

import androidx.compose.runtime.tooling.ComposeToolingApi
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.runtime.tooling.CompositionGroup
import androidx.compose.runtime.tooling.LocationSourceInformation
import androidx.compose.runtime.tooling.SourceInformation
import androidx.compose.runtime.tooling.parseSourceInformation
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.node.UiNode
import java.util.IdentityHashMap
import kotlin.math.abs

/** A line of source code. [packageHash] tells files with the same name apart, see [packageHashOf]. */
data class SourceLocation(val fileName: String, val line: Int, val packageHash: String?) {
	override fun toString(): String = "$fileName:$line"
}

/** The Compose compiler's short form of a package name, as found in its source information. */
fun packageHashOf(packageName: String): String = abs(packageName.hashCode()).toString(36)

/** A call of a composable function. */
class ComposableCall(
	val name: String,
	/** Where it was called, or null if the compiler did not record it. */
	val callSite: SourceLocation?,
	/** The arguments, as far as they can be recovered. */
	val parameters: List<Pair<String, Any?>>,
	val parent: ComposableCall?
) {
	val children: List<ComposableCall> get() = mutableChildren
	internal val mutableChildren = ArrayList<ComposableCall>()

	/** The nodes this call emitted itself, not through another call listed in [children]. */
	val nodes: List<UiNode> get() = mutableNodes
	internal val mutableNodes = ArrayList<UiNode>()

	/** Whether the call is written in the UI library or Compose itself, not in code that uses them. */
	val isFromLibrary: Boolean get() = callSite?.packageHash in libraryHashes
}

/** The composable calls of a composition, and which of them each node came from. */
class Inspection(val roots: List<ComposableCall>, private val owners: Map<UiNode, ComposableCall>) {
	/** The calls that led to [node], outermost first. Empty without source information. */
	fun pathTo(node: UiNode): List<ComposableCall> =
		generateSequence(owners[node]) { it.parent }.toList().asReversed()

	/**
	 * The call in user code that is closest to [node]: what to show as the node's composable and source line. Falls
	 * back to the innermost call.
	 */
	fun userCall(node: UiNode): ComposableCall? {
		val path = pathTo(node)
		return path.lastOrNull { it.callSite != null && !it.isFromLibrary } ?: path.lastOrNull()
	}
}

private val libraryHashes: Set<String> = listOf(
	"", ".animation", ".components.container", ".components.display", ".components.interactive", ".components.layout",
	".dsl", ".input", ".minecraft", ".surface"
).map { packageHashOf("dev.pandasystems.pandalib.ui$it") }.toSet() +
	listOf("androidx.compose.runtime", "androidx.compose.runtime.internal").map(::packageHashOf)

/** Calls that are how things are built rather than part of what is built. */
private val plumbing = setOf(
	"remember", "rememberComposableLambda", "<get-current>", "ReusableComposeNode", "emitNode", "emitGroup",
	"CompositionLocalProvider", "rememberUpdatedState", "key"
)

/** Reads the composable calls out of [data]. */
fun inspectComposition(data: CompositionData): Inspection {
	val walker = Walker()
	for (group in data.compositionGroups) walker.visit(group, parent = null, locations = null)
	return Inspection(walker.roots, walker.owners)
}

/** The call sites a group lists, handed out to the calls inside it in order. */
private class Locations(
	private val locations: List<LocationSourceInformation>,
	private val fileName: String?,
	private val packageHash: String?
) {
	private var next = 0

	/**
	 * Arguments are listed before the call they belong to, and are inside its range of the source. The runtime does not
	 * record the markers of some of them (`remember` and the like, for content that appears in a recomposition), which
	 * would leave their location to the call itself. A call that emits nodes cannot be an argument, so for one,
	 * [skipArguments] passes those locations by.
	 */
	fun take(skipArguments: Boolean): SourceLocation? {
		while (skipArguments && isArgumentOfLater(next)) next++
		if (next >= locations.size) {
			// Calls in a loop use the repeatable locations over again.
			next = locations.indexOfFirst { it.isRepeatable }
			if (next < 0) {
				next = locations.size
				return null
			}
		}
		val line = locations[next++].lineNumber
		return fileName?.let { SourceLocation(it, line, packageHash) }
	}

	private fun isArgumentOfLater(index: Int): Boolean {
		val location = locations.getOrNull(index) ?: return false
		if (location.offset < 0 || location.length < 0) return false
		return (index + 1 until locations.size).any {
			val later = locations[it]
			later.offset >= 0 && later.offset <= location.offset &&
				location.offset + location.length <= later.offset + later.length
		}
	}

	fun inner(info: SourceInformation) =
		Locations(info.locations, info.sourceFile ?: fileName, info.packageHash ?: packageHash)
}

private class Walker {
	val roots = ArrayList<ComposableCall>()
	val owners = IdentityHashMap<UiNode, ComposableCall>()

	fun visit(group: CompositionGroup, parent: ComposableCall?, locations: Locations?) {
		val raw = group.sourceInfo
		val info = raw?.let { runCatching { parseSourceInformation(it) }.getOrNull() }
		var call = parent
		var inside = locations

		if (raw != null && info != null) {
			// "C" marks a call. Other groups with information are blocks, such as the body of an `if`.
			val isCall = raw.startsWith("C")
			val callSite = if (isCall) locations?.take(skipArguments = emitsNodes(group)) else null
			inside = locations?.inner(info) ?: Locations(info.locations, info.sourceFile, info.packageHash)

			val name = info.functionName
			if (isCall && name != null && name !in plumbing) {
				val created = ComposableCall(name, callSite, parametersOf(group, info), parent)
				(parent?.mutableChildren ?: roots).add(created)
				call = created
			}
		}

		val node = group.node
		if (node is UiNode && call != null) {
			call.mutableNodes.add(node)
			owners[node] = call
		}
		for (child in group.compositionGroups) visit(child, call, inside)
	}

	private fun emitsNodes(group: CompositionGroup): Boolean =
		group.node is UiNode || group.compositionGroups.any(::emitsNodes)

	/**
	 * Arguments are not exposed by the runtime. A restartable function leaves behind a lambda that calls it again, and
	 * that lambda holds the receiver, the arguments in order, and then the compiler's bit masks. Anything that does not
	 * look exactly like that is left out.
	 */
	private fun parametersOf(group: CompositionGroup, info: SourceInformation): List<Pair<String, Any?>> {
		val names = info.parameters.mapNotNull { it.name }
		if (names.isEmpty() || names.size != info.parameters.size) return emptyList()
		return runCatching {
			val scope = group.data.firstOrNull { it?.javaClass?.name == "androidx.compose.runtime.RecomposeScopeImpl" }
				?: return emptyList()
			val block = scope.javaClass.getDeclaredField("block").apply { isAccessible = true }.get(scope)
				?: return emptyList()
			val captured = block.javaClass.declaredFields
				.filter { it.name.startsWith("arg$") }
				.sortedBy { it.name.removePrefix("arg$").toInt() }
				.map { it.isAccessible = true; it.get(block) }
				.dropWhile { it is UiScope }
			val masks = captured.drop(names.size)
			if (masks.isEmpty() || masks.any { it !is Int }) return emptyList()
			names.zip(captured)
		}.getOrDefault(emptyList())
	}
}
