package dev.pandasystems.pandalib.gradle

import groovy.lang.GroovyObject
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.configuration.BuildFeatures
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Property
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSet
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaLauncher
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.jvm.toolchain.JvmVendorSpec
import javax.inject.Inject

/**
 * Adds `runClientHotReload`, a copy of the client run that reloads changed code, to a Fabric Loom or ModDevGradle
 * project. The run is separate: the normal client run is not touched. It also sets the Compose compiler's
 * `includeSourceInformation`.
 *
 * The run is called `clientHotReload` in `loom.runs` / `neoForge.runs`, and can be configured there like any other.
 * Options are in [HotReloadExtension].
 */
abstract class HotReloadPlugin : Plugin<Project> {
	@get:Inject
	protected abstract val buildFeatures: BuildFeatures

	override fun apply(project: Project) {
		val extension = project.extensions.create("pandalibHotReload", HotReloadExtension::class.java)
		extension.setDefaults()

		val agent = project.configurations.create("pandalibHotReloadAgent") {
			isCanBeConsumed = false
			isTransitive = false
			attributes.attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
		}
		val version = HotReloadPlugin::class.java.`package`.implementationVersion
		agent.defaultDependencies {
			add(project.dependencies.create("dev.pandasystems:pandalib-ui-hotreload-agent:$version"))
		}

		var configured = false
		fun configure(extensionName: String, setUp: GroovyObject.() -> Unit) {
			check(!configured) { "PandaLib hot reload supports one of Loom and ModDevGradle per project" }
			configured = true
			val loader = project.extensions.getByName(extensionName) as GroovyObject

			@Suppress("UNCHECKED_CAST")
			val runs = loader.getProperty("runs") as NamedDomainObjectContainer<Any>
			runs.create("clientHotReload") { (this as GroovyObject).setUp() }
		}

		project.pluginManager.withPlugin("net.fabricmc.fabric-loom") {
			configure("loom") {
				invokeMethod("client", emptyArray<Any>())
				// Loom's IDE runs start the game without Gradle, so without what this plugin adds
				invokeMethod("ideConfigGenerated", arrayOf<Any>(false))
			}
		}
		project.pluginManager.withPlugin("net.neoforged.moddev") {
			configure("neoForge") {
				invokeMethod("client", emptyArray<Any>())
				invokeMethod("disableIdeRun", emptyArray<Any>())
			}
		}

		includeSourceInformationInDevelopment(project)

		project.afterEvaluate {
			check(configured) { "PandaLib hot reload needs the net.fabricmc.fabric-loom or net.neoforged.moddev plugin" }
			val options = HotReloadOptions(providers, extension)
			val watched = extension.watched.ifEmpty {
				listOf(extensions.getByType(JavaPluginExtension::class.java).sourceSets.getByName("main"))
			}.toList()
			configureTasks(this, watched, options)
			disableBuildCache(this, watched, options.disableBuildCache)
			warnWithoutConfigurationCache(this, buildFeatures, options.configurationCache)
		}
	}

	/**
	 * The inspector needs the Compose compiler's source information, which published mods do not. It is on when a run or
	 * hot reload task was asked for, and off otherwise, as for `build` and `publish`.
	 */
	private fun includeSourceInformationInDevelopment(project: Project) {
		val development = project.gradle.startParameter.taskNames.any {
			val task = it.substringAfterLast(':')
			task.startsWith("run") || task == "hotReloadClasses"
		}
		project.pluginManager.withPlugin("org.jetbrains.kotlin.plugin.compose") {
			val compose = project.extensions.getByName("composeCompiler") as GroovyObject

			@Suppress("UNCHECKED_CAST")
			(compose.getProperty("includeSourceInformation") as Property<Boolean>).set(development)
		}
	}

	private fun configureTasks(project: Project, sourceSets: List<SourceSet>, options: HotReloadOptions) {
		val java = project.extensions.getByType(JavaPluginExtension::class.java)
		val toolchains = project.extensions.getByType(JavaToolchainService::class.java)
		// The Java version the project itself builds for, which follows from the Minecraft version
		val languageVersion = java.toolchain.languageVersion.orElse(JavaLanguageVersion.of(25))

		val jetBrains = toolchains.launcherFor {
			this.languageVersion.set(languageVersion)
			vendor.set(JvmVendorSpec.JETBRAINS)
		}
		val fallback = toolchains.launcherFor { this.languageVersion.set(languageVersion) }
		val launcher = project.providers.provider<JavaLauncher> {
			// Missing and impossible to download is not a reason to fail the run
			runCatching { jetBrains.get() }.getOrElse { fallback.get() }
		}

		// A source set output knows the tasks that build it, also in another project: compilation and resources
		val outputs = sourceSets.map { it.output }
		project.tasks.register("hotReloadClasses") {
			group = "pandalib"
			description = "Compiles what the hot reload client watches. Run it with --continuous."
			dependsOn(outputs)
		}

		val agent = project.configurations.getByName("pandalibHotReloadAgent")
		project.tasks.named("runClientHotReload", JavaExec::class.java) {
			group = "pandalib"
			dependsOn(outputs)
			javaLauncher.set(launcher)

			val arguments = project.objects.newInstance(HotReloadArguments::class.java)
			arguments.agent.from(agent)
			sourceSets.forEach { arguments.classDirectories.from(it.output.classesDirs) }
			sourceSets.forEach { arguments.resourceDirectories.from(it.resources.srcDirs) }
			sourceSets.forEach { arguments.sourceDirectories.from(it.allSource.srcDirs) }
			arguments.runClasspath.from(project.provider { classpath })
			arguments.launcher.set(launcher)
			arguments.mixinHotSwap.set(options.mixinHotSwap)
			arguments.verboseTimings.set(options.verboseTimings)
			arguments.inspectorView.set(options.inspectorView)
			arguments.inspectorMode.set(options.inspectorMode)
			jvmArgumentProviders.add(arguments)
			inputs.files(agent)

			doFirst {
				if (!(this as JavaExec).javaLauncher.get().isJetBrainsRuntime()) {
					logger.warn("JetBrains Runtime is not available: only changes inside method bodies can be hotswapped.")
				}
			}
		}

		val runConfigurations = project.rootProject.layout.projectDirectory.dir(".run")
		project.tasks.register("hotReloadRunConfigurations", GenerateRunConfigurations::class.java) {
			group = "pandalib"
			description = "Writes the IntelliJ run configurations for hot reload."
			projectPath.set(project.path)
			directory.set(runConfigurations)
			configurationCache.set(options.configurationCache)
		}
		// Also on IDE import, so there is nothing to set up by hand
		if (project.providers.systemProperty("idea.sync.active").orNull == "true") {
			writeRunConfigurations(runConfigurations.asFile, project.path, options.configurationCache.get())
		}
	}
}
