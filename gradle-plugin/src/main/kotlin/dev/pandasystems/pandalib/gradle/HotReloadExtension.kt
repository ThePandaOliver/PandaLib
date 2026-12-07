package dev.pandasystems.pandalib.gradle

import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.tasks.SourceSet

/**
 * The `pandalibHotReload { }` block.
 *
 * Every option has a Gradle property too, for `gradle.properties` or `-P`. **The Gradle property wins** when both are
 * set.
 *
 * | Option | Default | Gradle property |
 * |---|---|---|
 * | [configurationCache] | `true` | `pandalib.hotreload.configurationCache` |
 * | [disableBuildCacheForReload] | `true` | `pandalib.hotreload.disableBuildCache` |
 * | [verboseTimings] | `false` | `pandalib.hotreload.verboseTimings` |
 * | [mixinHotSwap] | `false` | `pandalib.hotreload.mixin` |
 * | [inspectorView] | `auto` | `pandalib.inspector.view` |
 * | [inspectorMode] | as last left | `pandalib.inspector.mode` |
 */
abstract class HotReloadExtension {
	/**
	 * Whether the generated run configurations pass `--configuration-cache`, and whether a hot reload build without the
	 * configuration cache logs that it is slower. Default `true`.
	 *
	 * `false` never turns the cache off: enabling it in `gradle.properties` still applies.
	 *
	 * Gradle property: `pandalib.hotreload.configurationCache`.
	 */
	abstract val configurationCache: Property<Boolean>

	/**
	 * Whether the compile, KSP and resource tasks of a build started with `hotReloadClasses` or `runClientHotReload`
	 * leave the build cache alone. Restoring from it rewrites every output file and can lose Kotlin's incremental state.
	 * Other builds are never affected. Default `true`.
	 *
	 * Gradle property: `pandalib.hotreload.disableBuildCache`.
	 */
	abstract val disableBuildCacheForReload: Property<Boolean>

	/**
	 * Whether the game logs what happened to each changed class file on every reload. Default `false`.
	 *
	 * Gradle property: `pandalib.hotreload.verboseTimings`.
	 */
	abstract val verboseTimings: Property<Boolean>

	/**
	 * Also hotswap Mixin method bodies, with Mixin's own agent. Default `false`.
	 *
	 * Gradle property: `pandalib.hotreload.mixin`.
	 */
	abstract val mixinHotSwap: Property<Boolean>

	/**
	 * Where the UI inspector shows its tree and properties in the hot reload client: `auto`, `swing` (a window beside the
	 * game) or `ingame`. Default `auto`.
	 *
	 * Gradle property: `pandalib.inspector.view`.
	 */
	abstract val inspectorView: Property<String>

	/**
	 * How the inspector's window starts: `docked` or `detached`. By default as it was last left.
	 *
	 * Gradle property: `pandalib.inspector.mode`.
	 */
	abstract val inspectorMode: Property<String>

	internal val watched = mutableListOf<SourceSet>()

	/**
	 * Watches the classes and resources of [sourceSet]. Without any call, the project's `main` source set is watched.
	 * Projects with shared code call this for each source set that should reload.
	 */
	fun watch(sourceSet: SourceSet) {
		watched.add(sourceSet)
	}

	internal fun setDefaults() {
		configurationCache.convention(true)
		disableBuildCacheForReload.convention(true)
		verboseTimings.convention(false)
		mixinHotSwap.convention(false)
	}
}

/** The options as they apply: the Gradle property if set, else what the build script says. All read lazily. */
internal class HotReloadOptions(providers: ProviderFactory, extension: HotReloadExtension) {
	val configurationCache = providers.option("configurationCache", extension.configurationCache)
	val disableBuildCache = providers.option("disableBuildCache", extension.disableBuildCacheForReload)
	val verboseTimings = providers.option("verboseTimings", extension.verboseTimings)
	val mixinHotSwap = providers.option("mixin", extension.mixinHotSwap)
	val inspectorView: Provider<String> = providers.gradleProperty("pandalib.inspector.view").orElse(extension.inspectorView)
	val inspectorMode: Provider<String> = providers.gradleProperty("pandalib.inspector.mode").orElse(extension.inspectorMode)

	private fun ProviderFactory.option(name: String, scripted: Provider<Boolean>): Provider<Boolean> =
		gradleProperty("pandalib.hotreload.$name").map { it.trim().toBoolean() }.orElse(scripted)
}
