package dev.pandasystems.pandalib.gradle

import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.jvm.toolchain.JavaLauncher
import org.gradle.process.CommandLineArgumentProvider
import java.io.File

/** The JVM arguments of the hot reload client, worked out when it starts. */
abstract class HotReloadArguments : CommandLineArgumentProvider {
	@get:Internal
	abstract val agent: ConfigurableFileCollection

	@get:Internal
	abstract val classDirectories: ConfigurableFileCollection

	@get:Internal
	abstract val resourceDirectories: ConfigurableFileCollection

	/** Where the inspector looks for the file to open. */
	@get:Internal
	abstract val sourceDirectories: ConfigurableFileCollection

	/** The run's classpath, searched for Mixin when its hotswap is on. */
	@get:Internal
	abstract val runClasspath: ConfigurableFileCollection

	@get:Internal
	abstract val launcher: Property<JavaLauncher>

	@get:Internal
	abstract val mixinHotSwap: Property<Boolean>

	@get:Internal
	abstract val verboseTimings: Property<Boolean>

	@get:Internal
	abstract val inspectorView: Property<String>

	@get:Internal
	abstract val inspectorMode: Property<String>

	override fun asArguments(): Iterable<String> = buildList {
		if (launcher.get().isJetBrainsRuntime()) add("-XX:+AllowEnhancedClassRedefinition")
		add("-javaagent:${agent.singleFile.absolutePath}")
		add("-Dpandalib.hotreload=true")
		add("-Dpandalib.hotreload.classes=${classDirectories.files.joinPaths()}")
		add("-Dpandalib.hotreload.resources=${resourceDirectories.files.joinPaths()}")
		add("-Dpandalib.inspector.sources=${sourceDirectories.files.joinPaths()}")
		if (verboseTimings.get()) add("-Dpandalib.hotreload.verboseTimings=true")
		inspectorView.orNull?.let { add("-Dpandalib.inspector.view=$it") }
		inspectorMode.orNull?.let { add("-Dpandalib.inspector.mode=$it") }
		if (mixinHotSwap.get()) {
			val mixin = runClasspath.files.firstOrNull { it.name.startsWith("sponge-mixin") && it.extension == "jar" }
			if (mixin != null) {
				add("-javaagent:${mixin.absolutePath}")
				add("-Dmixin.hotSwap=true")
			}
		}
	}

	private fun Iterable<File>.joinPaths() = joinToString(File.pathSeparator) { it.absolutePath }
}

internal fun JavaLauncher.isJetBrainsRuntime(): Boolean = metadata.vendor.contains("JetBrains", ignoreCase = true)
