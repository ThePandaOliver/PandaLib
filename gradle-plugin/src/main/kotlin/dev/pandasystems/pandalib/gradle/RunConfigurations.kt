package dev.pandasystems.pandalib.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Writes IntelliJ run configurations: the game, the continuous compilation, and both together.
 */
@DisableCachingByDefault(because = "Writes three small files")
abstract class GenerateRunConfigurations : DefaultTask() {
	/** The path of the project the tasks are in, `:` for the root. */
	@get:Input
	abstract val projectPath: Property<String>

	/** Whether the Gradle runs pass `--configuration-cache`. */
	@get:Input
	abstract val configurationCache: Property<Boolean>

	@get:OutputDirectory
	abstract val directory: DirectoryProperty

	@TaskAction
	fun generate() =
		writeRunConfigurations(directory.get().asFile, projectPath.get(), configurationCache.get())
}

internal fun writeRunConfigurations(directory: File, projectPath: String, configurationCache: Boolean) {
	val prefix = if (projectPath == ":") ":" else "$projectPath:"
	val suffix = if (projectPath == ":") "" else " (${projectPath.trim(':').replace(':', ' ')})"
	val client = "Hot Reload Client$suffix"
	val compile = "Hot Reload Compile$suffix"
	val both = "Hot Reload$suffix"
	val flags = if (configurationCache) listOf("--configuration-cache") else emptyList()

	fun gradle(name: String, task: String, arguments: String) = """
		<component name="ProjectRunConfigurationManager">
		  <configuration default="false" name="$name" type="GradleRunConfiguration" factoryName="Gradle">
		    <ExternalSystemSettings>
		      <option name="externalProjectPath" value="${'$'}PROJECT_DIR${'$'}" />
		      <option name="externalSystemIdString" value="GRADLE" />
		      <option name="scriptParameters" value="$arguments" />
		      <option name="taskNames">
		        <list>
		          <option value="$prefix$task" />
		        </list>
		      </option>
		    </ExternalSystemSettings>
		    <method v="2" />
		  </configuration>
		</component>
	""".trimIndent()

	val compound = """
		<component name="ProjectRunConfigurationManager">
		  <configuration default="false" name="$both" type="CompoundRunConfigurationType">
		    <toRun name="$client" type="GradleRunConfiguration" />
		    <toRun name="$compile" type="GradleRunConfiguration" />
		    <method v="2" />
		  </configuration>
		</component>
	""".trimIndent()

	directory.mkdirs()
	fun write(name: String, content: String) {
		val file = File(directory, name.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_') + ".run.xml")
		if (!file.exists() || file.readText() != content) file.writeText(content)
	}
	write(client, gradle(client, "runClientHotReload", flags.joinToString(" ")))
	write(compile, gradle(compile, "hotReloadClasses", (listOf("--continuous") + flags).joinToString(" ")))
	write(both, compound)
}
