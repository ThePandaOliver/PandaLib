package dev.pandasystems.pandalib.ui.hotreload

import java.nio.file.Path

interface UiSourceHotReloadContext {
	fun addPriorityClassRoot(path: Path)
	fun getWatchClassRoots(): List<Path>
	fun getExcludedClasses(): Set<String>
	/** A source change was detected and compilation is starting. */
	fun onCompileStarted()
	fun onCompiledClasses(changedClasses: Set<String>)
	fun onCompileError(error: Throwable?)
}

interface UiSourceHotReloadHook {
	fun initialize(context: UiSourceHotReloadContext)
	fun registerClassRoot(classRoot: Path, entryPackage: String)
	fun addSourceDirectory(sourceDir: Path)
	fun shutdown()
}
