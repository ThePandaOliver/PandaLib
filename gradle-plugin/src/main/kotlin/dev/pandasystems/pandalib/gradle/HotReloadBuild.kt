package dev.pandasystems.pandalib.gradle

import org.gradle.api.Project
import org.gradle.api.configuration.BuildFeatures
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.SourceSet

/*
 * What differs in a build started for hot reload. That is decided from the requested task names, which are known while
 * configuring and are part of the configuration cache key, and never from the task graph.
 */

private val reloadTasks = setOf("hotReloadClasses", "runClientHotReload")

/** Whether one of the hot reload tasks of [project] was asked for. Abbreviated task names are not recognised. */
internal fun isHotReloadBuild(project: Project): Boolean = project.gradle.startParameter.taskNames.any {
	val task = it.substringAfterLast(':')
	if (task !in reloadTasks) return@any false
	// Without a path, Gradle runs the task in every project that has it
	val path = it.substringBeforeLast(':', missingDelimiterValue = "").trim(':')
	':' !in it || path == project.path.trim(':')
}

/** Says once that every cycle of this build will be slow. */
internal fun warnWithoutConfigurationCache(project: Project, features: BuildFeatures, wanted: Provider<Boolean>) {
	if (!isHotReloadBuild(project) || !wanted.get()) return
	if (features.configurationCache.active.getOrElse(false)) return
	val warned = project.gradle.extensions.extraProperties
	if (warned.has("pandalibHotReloadWarned")) return
	warned.set("pandalibHotReloadWarned", true)
	project.logger.warn(
		"PandaLib hot reload: the configuration cache is off, so every reload cycle is several seconds slower. " +
			"Pass --configuration-cache or set org.gradle.configuration-cache=true in gradle.properties " +
			"(pandalib.hotreload.configurationCache=false hides this)."
	)
}

/**
 * Keeps the build cache away from the tasks that build [watched] and `main` of every project that has one of them, which
 * is also what the run uses.
 */
internal fun disableBuildCache(project: Project, watched: List<SourceSet>, disable: Provider<Boolean>) {
	if (!isHotReloadBuild(project)) return
	// A source set does not know its project, and shared code lives in another one
	for (owner in project.rootProject.allprojects) {
		val sourceSets = owner.extensions.findByType(JavaPluginExtension::class.java)?.sourceSets ?: continue
		val owned = sourceSets.filter { set -> watched.any { it === set } }
		if (owned.isEmpty() && owner != project) continue
		val names = (owned + listOfNotNull(sourceSets.findByName("main"))).flatMap(::taskNames).toSet()
		owner.tasks.configureEach {
			if (name in names) outputs.doNotCacheIf("hot reload") { disable.get() }
		}
	}
}

private fun taskNames(sourceSet: SourceSet) = listOf(
	sourceSet.compileJavaTaskName,
	sourceSet.getCompileTaskName("kotlin"),
	sourceSet.getTaskName("ksp", "Kotlin"),
	sourceSet.processResourcesTaskName
)
