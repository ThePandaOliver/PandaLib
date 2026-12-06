package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.ClassRoots
import dev.pandasystems.pandalib.ui.hotreload.HotReloadStatus
import dev.pandasystems.pandalib.ui.hotreload.KotlinSourceCompiler
import dev.pandasystems.pandalib.ui.hotreload.ReloadLoader
import dev.pandasystems.pandalib.ui.hotreload.ReloadPackages
import dev.pandasystems.pandalib.ui.hotreload.SourceReloader
import dev.pandasystems.pandalib.ui.input.UiSoundFeedback
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.MinecraftTextMeasurer
import dev.pandasystems.pandalib.ui.render.SizedDrawScope
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import dev.pandasystems.pandalib.ui.surface.ManagedComposition
import kotlinx.coroutines.Dispatchers
import java.io.Closeable
import java.nio.file.Path

/**
 * Marks the hooks that development tools, such as the `pandalib-ui-preview` module, build on. They are not meant
 * for mods and may change without notice.
 */
@RequiresOptIn(message = "This is a development tooling API of PandaLib UI and may change without notice.")
@Retention(AnnotationRetention.BINARY)
annotation class PandaDevApi

/** A UI composition that tools can lay out, rebuild after a code change, and dispose. */
@PandaDevApi
interface DevComposition {
	/** The live host, or null if none has been created yet. */
	val current: CompositionHost?

	/** Lays out at the given size. A failure in the UI code shows an error card instead of throwing. */
	fun layout(width: Int, height: Int): CompositionHost

	/** Rebuilds the UI from the newest code. [keepState] carries remembered values over. */
	fun restart(keepState: Boolean)

	fun dispose()
}

/** Watches sources and recompiles them; see [UiDevApi.startReloader]. */
@PandaDevApi
interface DevReloader : Closeable {
	/** Recompiles every source file, for when an edit was missed. */
	fun reloadAll()
}

/** The part of the UI library that dev tools may use. Everything else stays internal. */
@PandaDevApi
object UiDevApi {
	/** The system property that lists the packages that are hot reloaded, shared with in-game hot reload. */
	const val PACKAGES_PROPERTY = ReloadPackages.PROPERTY

	fun parsePackages(raw: String?): List<String> = ReloadPackages.parse(raw)

	fun includesClass(packages: List<String>, className: String): Boolean = ReloadPackages.includesClass(packages, className)

	/** The compiled-class directories of the running project. */
	fun classRoots(): List<Path> = ClassRoots.discover()

	fun sourceDirectories(classRoots: List<Path>): List<Path> = ClassRoots.sourceDirectories(classRoots)

	/** Whether `kotlin-compiler-embeddable` is on the class path. */
	fun isCompilerAvailable(): Boolean = KotlinSourceCompiler.isAvailable()

	/** The class directories a reload [loader] reads from, newest first, or null if it is not one. */
	fun loaderRoots(loader: ClassLoader): List<Path>? = (loader as? ReloadLoader)?.roots

	/**
	 * Starts recompiling changed sources of [packages]. [onResult] gets a loader for the new code, or the error;
	 * it is called on a background thread. Call [reloadFinished] once the result has been applied.
	 */
	fun startReloader(
		classRoots: List<Path>,
		sourceDirs: List<Path>,
		parent: ClassLoader,
		packages: List<String>,
		onResult: (loader: ClassLoader?, error: Throwable?) -> Unit
	): DevReloader = SourceReloader(classRoots, sourceDirs, parent, { packages }, { true }, onResult)

	/** Tells the dev status that a reload result was applied ([error] if it failed). */
	fun reloadFinished(error: Throwable?) {
		if (error == null) HotReloadStatus.clearError() else HotReloadStatus.reportError(error)
		HotReloadStatus.finish()
	}

	/** Whether UI nodes remember the source line that created them. Off by default because it costs time. */
	var recordSourceLocations: Boolean
		get() = SourceTrace.capturing
		set(value) {
			SourceTrace.capturing = value
		}

	/** Where [node] was created, innermost first. Empty unless [recordSourceLocations] was on. */
	fun sourceLocations(node: UiNode): List<SourceFrame> = node.debugSource?.frames.orEmpty()

	/** A readable name for the kind of [node]: `Column`, `Text`, ... */
	fun nodeName(node: UiNode): String =
		node.typeKey.let { if (it is Class<*>) it.simpleName else it::class.java.simpleName }.removeSuffix("TypeKey").ifBlank { "Node" }

	/** Opens [frame] in the IDE (see `pandalib.ui.dev.editor`), looking for the file in [sourceDirs]. */
	fun openInIde(frame: SourceFrame, sourceDirs: Collection<Path>) = IdeBridge.open(frame, sourceDirs = sourceDirs)

	/** Replaces what needs the running game: text is measured with [measurer], and clicks make no sound. */
	fun useWithoutGame(measurer: TextMeasurer) {
		MinecraftTextMeasurer.replacement = measurer
		UiSoundFeedback.clickSoundPlayer = {}
	}

	/** A composition of [content] that survives errors in it and can be restarted on new code. */
	fun createComposition(content: UiScope.() -> Unit): DevComposition = ManagedComposition(Dispatchers.Unconfined, true, content)

	/** Draws a laid out tree into [scope]. */
	fun render(root: UiNode, scope: SizedDrawScope) = dev.pandasystems.pandalib.ui.render.renderUiTree(root, scope)
}
