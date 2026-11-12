package dev.pandasystems.pandalib.ui.hotreload.source

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2JVMCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.jetbrains.kotlin.config.Services
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean
import javax.tools.ToolProvider
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively

internal class UiSourceCompileException(message: String) : RuntimeException(message)

internal class IncrementalUiCompiler(
	private val outputClassesDir: Path,
	private val extraClasspathProvider: () -> List<Path> = { emptyList() }
) {
	private val kotlinCompiler = K2JVMCompiler()
	private val warmedUp = AtomicBoolean(false)

	@Volatile
	private var cachedStaticClasspath: List<Path>? = null

	@Synchronized
	@OptIn(ExperimentalPathApi::class)
	fun warmUp(watchClassRoots: List<Path>) {
		if (!warmedUp.compareAndSet(false, true)) return
		val tempDir = Files.createTempDirectory("pandalib-ui-warmup")
		try {
			val dummyFile = tempDir.resolve("__PandaLibHotReloadWarmup.kt")
			val stageDir = tempDir.resolve("out")
			Files.createDirectories(stageDir)
			Files.writeString(dummyFile, "private class __PandaLibHotReloadWarmup\n")
			val classpathString = buildClasspath(watchClassRoots).joinToString(File.pathSeparator) { it.toString() }
			compileKotlinFiles(
				kotlinFiles = listOf(dummyFile),
				stagingDir = stageDir,
				classpath = classpathString,
				friendPaths = watchClassRoots
			)
		} finally {
			runCatching { tempDir.deleteRecursively() }
		}
	}

	@Synchronized
	@OptIn(ExperimentalPathApi::class)
	fun compileFiles(
		files: Set<Path>,
		watchClassRoots: List<Path>,
		excludedClasses: Set<String>
	): Set<String> {
		warmedUp.set(true)
		val existingFiles = files.filter { Files.isRegularFile(it) }
		if (existingFiles.isEmpty()) return emptySet()

		val kotlinFiles = existingFiles.filter { it.fileName.toString().endsWith(".kt") }
		val javaFiles = existingFiles.filter { it.fileName.toString().endsWith(".java") }

		val stagingDir = Files.createTempDirectory("pandalib-ui-stage")
		try {
			val classpathEntries = buildClasspath(watchClassRoots)
			val classpathString = classpathEntries.joinToString(File.pathSeparator) { it.toString() }

			if (kotlinFiles.isNotEmpty()) {
				compileKotlinFiles(
					kotlinFiles = kotlinFiles,
					stagingDir = stagingDir,
					classpath = classpathString,
					friendPaths = watchClassRoots
				)
			}

			if (javaFiles.isNotEmpty()) {
				val javaClasspath = buildString {
					append(stagingDir.toAbsolutePath())
					if (classpathString.isNotEmpty()) {
						append(File.pathSeparatorChar)
						append(classpathString)
					}
				}
				compileJavaFiles(
					javaFiles = javaFiles,
					stagingDir = stagingDir,
					classpath = javaClasspath
				)
			}

			val compiledClassNames = LinkedHashSet<String>()
			Files.walk(stagingDir).use { stream ->
				stream.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".class") }
					.forEach { classFile ->
						val relative = stagingDir.relativize(classFile)
						val className = relative.toString()
							.replace(File.separatorChar, '.')
							.replace('/', '.')
							.removeSuffix(".class")

						if (className in excludedClasses) {
							return@forEach
						}

						val target = outputClassesDir.resolve(relative)
						target.parent?.let { Files.createDirectories(it) }
						Files.copy(classFile, target, StandardCopyOption.REPLACE_EXISTING)
						compiledClassNames.add(className)
					}
			}

			return compiledClassNames
		} finally {
			runCatching { stagingDir.deleteRecursively() }
		}
	}

	private fun compileKotlinFiles(
		kotlinFiles: List<Path>,
		stagingDir: Path,
		classpath: String,
		friendPaths: List<Path>
	) {
		val errors = ArrayList<String>()
		val collector = object : MessageCollector {
			override fun clear() {
				errors.clear()
			}

			override fun hasErrors(): Boolean = errors.isNotEmpty()

			override fun report(
				severity: CompilerMessageSeverity,
				message: String,
				location: CompilerMessageSourceLocation?
			) {
				if (severity.isError) {
					val loc = if (location != null) {
						val fileName = Path.of(location.path).fileName?.toString() ?: location.path
						"$fileName:${location.line}:${location.column}: "
					} else {
						""
					}
					errors.add("$loc$message")
				}
			}
		}

		val featureVersion = Runtime.version().feature().coerceIn(8, 25)
		val jvmTarget = if (featureVersion == 8) "1.8" else featureVersion.toString()

		val args = K2JVMCompilerArguments().apply {
			freeArgs = kotlinFiles.map { it.toAbsolutePath().toString() }
			destination = stagingDir.toAbsolutePath().toString()
			this.classpath = classpath
			this.jvmTarget = jvmTarget
			noStdlib = true
			noReflect = true
			suppressWarnings = true
			if (friendPaths.isNotEmpty()) {
				this.friendPaths = friendPaths.map { it.toAbsolutePath().toString() }.toTypedArray()
			}
		}

		val exitCode = kotlinCompiler.exec(collector, Services.EMPTY, args)
		if (exitCode != ExitCode.OK || collector.hasErrors()) {
			val details = if (errors.isNotEmpty()) {
				errors.joinToString("\n")
			} else {
				"Kotlin compiler exited with $exitCode"
			}
			throw UiSourceCompileException(details)
		}
	}

	private fun compileJavaFiles(
		javaFiles: List<Path>,
		stagingDir: Path,
		classpath: String
	) {
		val compiler = ToolProvider.getSystemJavaCompiler()
			?: throw UiSourceCompileException("System Java compiler is unavailable on this runtime")

		val errBuffer = ByteArrayOutputStream()
		val args = ArrayList<String>().apply {
			if (classpath.isNotEmpty()) {
				add("-classpath")
				add(classpath)
			}
			add("-d")
			add(stagingDir.toAbsolutePath().toString())
			for (file in javaFiles) {
				add(file.toAbsolutePath().toString())
			}
		}

		val result = compiler.run(null, null, errBuffer, *args.toTypedArray())
		if (result != 0) {
			val details = errBuffer.toString(Charsets.UTF_8).trim()
				.ifEmpty { "Java compiler exited with code $result" }
			throw UiSourceCompileException(details)
		}
	}

	private fun buildClasspath(watchClassRoots: List<Path>): List<Path> {
		val result = LinkedHashSet<Path>()

		fun addIfUsable(path: Path?) {
			if (path == null) return
			val normalized = path.toAbsolutePath().normalize()
			if (Files.exists(normalized) && !isSkippedClasspathEntry(normalized)) {
				result.add(normalized)
			}
		}

		addIfUsable(outputClassesDir)
		watchClassRoots.forEach(::addIfUsable)
		extraClasspathProvider().forEach(::addIfUsable)
		getOrCollectStaticClasspath().forEach(::addIfUsable)

		return result.toList()
	}

	private fun getOrCollectStaticClasspath(): List<Path> {
		cachedStaticClasspath?.let { return it }
		val result = LinkedHashSet<Path>()

		fun addIfExists(path: Path?) {
			if (path == null) return
			val normalized = path.toAbsolutePath().normalize()
			if (Files.exists(normalized) && !isSkippedClasspathEntry(normalized)) {
				result.add(normalized)
			}
		}

		fun addUri(uri: URI?) {
			if (uri == null) return
			val raw = uri.toString()
			val resolved = when {
				uri.scheme == "file" -> runCatching { Path.of(uri) }.getOrNull()
				raw.startsWith("union:") -> {
					val trimmed = raw.removePrefix("union:").substringBefore('#')
					val normalized = if (trimmed.startsWith("/") && trimmed.length > 2 && trimmed[2] == ':') {
						trimmed.substring(1)
					} else {
						trimmed
					}
					runCatching { Path.of(normalized) }.getOrNull()
				}
				else -> null
			}
			addIfExists(resolved)
		}

		fun addPropertyPaths(propertyName: String) {
			val value = System.getProperty(propertyName) ?: return
			if (value.isBlank()) return
			for (entry in value.split(File.pathSeparatorChar)) {
				val trimmed = entry.trim()
				if (trimmed.isNotEmpty()) {
					runCatching { Path.of(trimmed) }.getOrNull()?.let(::addIfExists)
				}
			}
		}

		addPropertyPaths("java.class.path")
		addPropertyPaths("jdk.module.path")
		addPropertyPaths("legacyClassPath")

		val seenLoaders = HashSet<ClassLoader>()
		fun collectFromLoader(start: ClassLoader?) {
			var current = start
			while (current != null && seenLoaders.add(current)) {
				if (current is URLClassLoader) {
					for (url in current.urLs) {
						runCatching { url.toURI() }.getOrNull()?.let(::addUri)
					}
				}
				current = current.parent
			}
		}

		collectFromLoader(Thread.currentThread().contextClassLoader)
		collectFromLoader(IncrementalUiCompiler::class.java.classLoader)

		runCatching {
			val layers = LinkedHashSet<ModuleLayer>()
			layers.add(ModuleLayer.boot())
			IncrementalUiCompiler::class.java.module.layer?.let { layers.add(it) }
			for (layer in layers) {
				for (resolvedModule in layer.configuration().modules()) {
					resolvedModule.reference().location().ifPresent { addUri(it) }
				}
			}
		}

		val collected = result.toList()
		cachedStaticClasspath = collected
		return collected
	}

	private fun isSkippedClasspathEntry(path: Path): Boolean {
		val fileName = path.fileName?.toString() ?: return false
		if (!fileName.endsWith(".jar")) return false
		return fileName.startsWith("kotlin-compiler-") ||
			fileName.startsWith("kotlin-daemon-") ||
			fileName.contains("-natives-")
	}
}
