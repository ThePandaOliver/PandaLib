import org.gradle.api.Project
import org.gradle.api.plugins.BasePluginExtension
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.getByType

const val UI_RELOAD_PACKAGES_PROPERTY = "pandalib.ui.dev.packages"

/**
 * The packages UI hot reload may recompile, comma separated. Set the Gradle property `pandalib.ui.dev.packages`
 * to change it; by default it is `<group>.<archive name without loader suffix>.ui`.
 */
fun Project.uiReloadPackages(): String {
	val configured = findProperty(UI_RELOAD_PACKAGES_PROPERTY)?.toString()?.trim()
	if (!configured.isNullOrEmpty()) return configured
	val name = extensions.getByType<BasePluginExtension>().archivesName.get()
		.replace(Regex("-(common|fabric|neoforge)$"), "")
		.replace(Regex("[^A-Za-z0-9_]"), "")
		.lowercase()
	return "$group.$name.ui"
}

/** The system properties the dev runs get for the UI dev tools. */
fun Project.uiDevProperties(): Map<String, String> = buildMap {
	put(UI_RELOAD_PACKAGES_PROPERTY, uiReloadPackages())
	// Optional editor command for the inspector, e.g. `code.cmd -g {file}:{line}`; IntelliJ needs none.
	findProperty("pandalib.ui.dev.editor")?.toString()?.takeIf { it.isNotBlank() }?.let { put("pandalib.ui.dev.editor", it) }
}

/**
 * Registers a task that opens the UI preview window for the `@UiPreview` functions of [sourceSet], without starting
 * the game. It uses the same package whitelist and hot reload as the dev runs; see [uiDevProperties].
 *
 * Pass a preview to open first, or render it to a file without a window, through `--args`:
 * `./gradlew uiPreview --args="--preview Showcase"` or `--args="--png build/showcase.png"`.
 */
fun Project.registerUiPreviewTask(sourceSet: SourceSet, name: String = "uiPreview"): TaskProvider<JavaExec> =
	tasks.register<JavaExec>(name) {
		group = "pandalib"
		description = "Opens the UI preview window for @UiPreview functions."
		dependsOn(sourceSet.classesTaskName)
		classpath = sourceSet.runtimeClasspath
		mainClass.set("dev.pandasystems.pandalib.ui.preview.window.UiPreviewMain")
		workingDir = rootProject.projectDir
		uiDevProperties().forEach { (key, value) -> systemProperty(key, value) }
	}
