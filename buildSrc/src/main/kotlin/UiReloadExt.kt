import org.gradle.api.Project
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

/** The system properties the preview gets for the UI dev tools. */
fun Project.uiDevProperties(): Map<String, String> = buildMap {
	// Optional editor command for the inspector, e.g. `code.cmd -g {file}:{line}`; IntelliJ needs none.
	findProperty("pandalib.ui.dev.editor")?.toString()?.takeIf { it.isNotBlank() }?.let { put("pandalib.ui.dev.editor", it) }
}

/**
 * Registers a task that opens the UI preview window for the `@UiPreview` functions of [sourceSet], without starting
 * the game. It reloads edited sources as you save.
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
		// The embedded Kotlin compiler uses sun.misc.Unsafe, which Java 24+ warns about on every start.
		jvmArgs("--sun-misc-unsafe-memory-access=allow")
		uiDevProperties().forEach { (key, value) -> systemProperty(key, value) }
	}
