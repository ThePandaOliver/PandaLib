package dev.pandasystems.pandalib.gradle

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Builds small projects with the plugin. A stand-in under ModDevGradle's id takes its place, which is enough because the
 * plugin only reaches the loader's plugin dynamically, and keeps Minecraft out of the test.
 */
class HotReloadPluginTest {
	// A Gradle daemon may still hold files on Windows
	@TempDir(cleanup = CleanupMode.ON_SUCCESS)
	lateinit var directory: File

	@BeforeEach
	fun createProject() {
		write(
			"buildSrc/build.gradle", """
			plugins { id 'groovy-gradle-plugin' }
			"""
		)
		write(
			"buildSrc/src/main/groovy/net.neoforged.moddev.gradle", """
			class FakeRun {
				final String name
				FakeRun(String name) { this.name = name }
				void client() {}
				void disableIdeRun() {}
			}
			class FakeLoader {
				NamedDomainObjectContainer<FakeRun> runs
			}
			def loader = extensions.create('neoForge', FakeLoader)
			loader.runs = objects.domainObjectContainer(FakeRun) { String name -> new FakeRun(name) }
			loader.runs.all { run ->
				tasks.register('run' + run.name.capitalize(), JavaExec) {
					classpath = sourceSets.main.runtimeClasspath
					mainClass = 'Main'
				}
			}
			"""
		)
		write(
			"settings.gradle", """
			rootProject.name = 'consumer'
			include 'common'
			buildCache { local { directory = file('build-cache') } }
			"""
		)
		write("common/build.gradle", "plugins { id 'java' }")
		write("common/src/main/java/Shared.java", shared("A"))
		writeBuildScript()
		write("src/main/java/Main.java", main("A"))
		write(
			"src/main/java/Agent.java", """
			public class Agent {
				public static void premain(String arguments, java.lang.instrument.Instrumentation instrumentation) {}
			}
			"""
		)
	}

	private fun writeBuildScript(options: String = "") = write(
		"build.gradle", """
		plugins {
			id 'java'
			id 'net.neoforged.moddev'
			id 'dev.pandasystems.pandalib.hotreload'
		}
		evaluationDependsOn(':common')
		jar { manifest { attributes('Premain-Class': 'Agent') } }
		// Stands in for the agent, and under another name for Mixin's
		def mixin = tasks.register('fakeMixin', Copy) {
			from(tasks.jar)
			into(layout.buildDirectory.dir('mixin'))
			rename { 'sponge-mixin-test.jar' }
		}
		dependencies {
			pandalibHotReloadAgent files(tasks.jar)
			runtimeOnly files(layout.buildDirectory.file('mixin/sponge-mixin-test.jar')) { builtBy(mixin) }
		}
		pandalibHotReload {
			watch(sourceSets.main)
			watch(project(':common').sourceSets.main)
			$options
		}
		"""
	)

	private fun main(value: String) = """
		public class Main {
			public static void main(String[] arguments) {
				System.out.println("$value " + java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments());
			}
		}
		"""

	private fun shared(value: String) = "public class Shared { public static String value() { return \"$value\"; } }"

	private fun write(path: String, content: String) {
		val file = File(directory, path)
		file.parentFile.mkdirs()
		file.writeText(content.trimIndent())
	}

	private fun gradle(vararg arguments: String): BuildResult = GradleRunner.create()
		.withProjectDir(directory)
		.withPluginClasspath()
		.withArguments(*arguments)
		.build()

	@Test
	fun `the configuration cache is reused by the second hot reload build`() {
		val first = gradle("hotReloadClasses", "--configuration-cache")
		assertTrue("Configuration cache entry stored" in first.output, first.output)

		write("src/main/java/Main.java", main("B"))
		val second = gradle("hotReloadClasses", "--configuration-cache")

		assertTrue("Reusing configuration cache" in second.output, second.output)
		assertEquals(TaskOutcome.SUCCESS, second.task(":compileJava")?.outcome)
	}

	@Test
	fun `the run is configuration cache compatible and gets the options as JVM arguments`() {
		val plain = gradle("runClientHotReload", "--configuration-cache")
		assertTrue("-Dpandalib.hotreload=true" in plain.output, plain.output)
		assertFalse("verboseTimings" in plain.output)
		assertFalse("mixin.hotSwap" in plain.output)
		assertFalse("pandalib.inspector.view" in plain.output)
		val again = gradle("runClientHotReload", "--configuration-cache")
		assertTrue("Reusing configuration cache" in again.output, again.output)

		writeBuildScript("verboseTimings = true\nmixinHotSwap = true\ninspectorView = 'ingame'\ninspectorMode = 'detached'")
		val scripted = gradle("runClientHotReload", "--configuration-cache")
		assertTrue("-Dpandalib.hotreload.verboseTimings=true" in scripted.output, scripted.output)
		assertTrue("-Dmixin.hotSwap=true" in scripted.output)
		assertTrue("-Dpandalib.inspector.view=ingame" in scripted.output)
		assertTrue("-Dpandalib.inspector.mode=detached" in scripted.output)

		val overridden = gradle(
			"runClientHotReload", "-Ppandalib.hotreload.verboseTimings=false", "-Ppandalib.hotreload.mixin=false",
			"-Ppandalib.inspector.view=swing"
		)
		assertFalse("verboseTimings" in overridden.output, overridden.output)
		assertFalse("mixin.hotSwap" in overridden.output)
		assertTrue("-Dpandalib.inspector.view=swing" in overridden.output)
	}

	/** Compiles A, then B, then A again, whose outputs are then in the build cache. */
	private fun toggle(task: String, vararg extra: String): BuildResult {
		val arguments = arrayOf(task, "--build-cache", *extra)
		gradle(*arguments)
		write("src/main/java/Main.java", main("B"))
		write("common/src/main/java/Shared.java", shared("B"))
		gradle(*arguments)
		write("src/main/java/Main.java", main("A"))
		write("common/src/main/java/Shared.java", shared("A"))
		return gradle(*arguments)
	}

	private fun BuildResult.compiled() = listOf(task(":compileJava")?.outcome, task(":common:compileJava")?.outcome)

	@Test
	fun `a hot reload build does not take compilations from the build cache`() {
		val result = toggle("hotReloadClasses", "--configuration-cache")

		assertEquals(listOf(TaskOutcome.SUCCESS, TaskOutcome.SUCCESS), result.compiled(), result.output)
	}

	@Test
	fun `other builds keep using the build cache`() {
		val result = toggle("classes")

		assertEquals(listOf(TaskOutcome.FROM_CACHE, TaskOutcome.FROM_CACHE), result.compiled(), result.output)
	}

	@Test
	fun `the build cache can be kept from the build script`() {
		writeBuildScript("disableBuildCacheForReload = false")

		val result = toggle("hotReloadClasses")

		assertEquals(listOf(TaskOutcome.FROM_CACHE, TaskOutcome.FROM_CACHE), result.compiled(), result.output)
	}

	@Test
	fun `the build cache can be kept with a property`() {
		val result = toggle("hotReloadClasses", "-Ppandalib.hotreload.disableBuildCache=false")

		assertEquals(listOf(TaskOutcome.FROM_CACHE, TaskOutcome.FROM_CACHE), result.compiled(), result.output)
	}

	private fun BuildResult.warnings() = output.lines().count { "the configuration cache is off" in it }

	@Test
	fun `a hot reload build without the configuration cache says so once`() {
		assertEquals(1, gradle("hotReloadClasses").warnings())
		assertEquals(0, gradle("hotReloadClasses", "--configuration-cache").warnings())
		assertEquals(0, gradle("classes").warnings())
		assertEquals(0, gradle("hotReloadClasses", "-Ppandalib.hotreload.configurationCache=false").warnings())

		writeBuildScript("configurationCache = false")
		assertEquals(0, gradle("hotReloadClasses").warnings())
		assertEquals(1, gradle("hotReloadClasses", "-Ppandalib.hotreload.configurationCache=true").warnings())
	}

	private fun runConfigurationArguments(vararg extra: String): List<String> {
		gradle("hotReloadRunConfigurations", *extra)
		return listOf("Hot_Reload_Client", "Hot_Reload_Compile").map { name ->
			val text = File(directory, ".run/$name.run.xml").readText()
			Regex("""name="scriptParameters" value="([^"]*)"""").find(text)!!.groupValues[1]
		}
	}

	@Test
	fun `the run configurations pass the configuration cache flag unless switched off`() {
		val on = listOf("--configuration-cache", "--continuous --configuration-cache")
		val off = listOf("", "--continuous")

		assertEquals(on, runConfigurationArguments())
		assertEquals(off, runConfigurationArguments("-Ppandalib.hotreload.configurationCache=false"))

		writeBuildScript("configurationCache = false")
		assertEquals(off, runConfigurationArguments())
		assertEquals(on, runConfigurationArguments("-Ppandalib.hotreload.configurationCache=true"))
	}
}
