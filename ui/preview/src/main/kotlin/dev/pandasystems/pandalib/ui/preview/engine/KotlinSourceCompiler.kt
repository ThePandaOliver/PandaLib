package dev.pandasystems.pandalib.ui.preview.engine

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2JVMCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.jetbrains.kotlin.config.Services
import java.io.File
import java.net.URI
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path

internal class CompileError(message: String) : RuntimeException(message)

/**
 * Compiles Kotlin files in-process with the embedded compiler (an optional dev dependency, so only touch this
 * object after [isAvailable]). The first compile is slow; later ones are fast because the compiler stays loaded.
 */
internal object KotlinSourceCompiler {
	fun isAvailable(): Boolean =
		runCatching { Class.forName("org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", false, javaClass.classLoader) }.isSuccess

	private val compiler by lazy { K2JVMCompiler() }

	/** [classpath] is searched before the running game's own classes; [friends] may use `internal` declarations. */
	@Synchronized
	fun compile(files: Collection<Path>, out: Path, classpath: List<Path>, friends: List<Path>) {
		val errors = ArrayList<String>()
		val collector = object : MessageCollector {
			override fun clear() = errors.clear()
			override fun hasErrors() = errors.isNotEmpty()
			override fun report(severity: CompilerMessageSeverity, message: String, location: CompilerMessageSourceLocation?) {
				if (severity.isError) {
					val where = location?.let { "${Path.of(it.path).fileName}:${it.line}: " }.orEmpty()
					errors.add(where + message)
				}
			}
		}
		val args = K2JVMCompilerArguments().apply {
			freeArgs = files.map { it.toAbsolutePath().toString() }
			destination = out.toAbsolutePath().toString()
			this.classpath = (classpath + staticClasspath).joinToString(File.pathSeparator)
			jvmTarget = Runtime.version().feature().coerceIn(8, 25).let { if (it == 8) "1.8" else it.toString() }
			noStdlib = true
			noReflect = true
			suppressWarnings = true
			lambdas = "class" // so lambdas passed as UI content stay reloadable; see ReloadableLambda
			friendPaths = friends.map { it.toAbsolutePath().toString() }.toTypedArray()
			pluginClasspaths = compilerPlugins.map { it.toString() }.toTypedArray()
		}
		val exit = compiler.exec(collector, Services.EMPTY, args)
		if (exit != ExitCode.OK || errors.isNotEmpty()) {
			if (compilerPlugins.isEmpty() && files.any { "@Serializable" in Files.readString(it) }) {
				errors.add(0, "These files use @Serializable: add kotlin-serialization-compiler-plugin-embeddable to your dev runtime classpath.")
			}
			throw CompileError(errors.joinToString("\n").ifEmpty { "Kotlin compiler exited with $exit" })
		}
	}

	/** Jars with the game or a mod loader in them. UI code is compiled without them, so using them is an error. */
	private fun isGameJar(path: Path): Boolean = runCatching {
		java.util.zip.ZipFile(path.toFile()).use { zip ->
			GAME_MARKERS.any { zip.getEntry(it) != null }
		}
	}.getOrDefault(false)

	private val GAME_MARKERS = listOf(
		"net/minecraft/client/Minecraft.class", "net/minecraft/world/item/ItemStack.class", "net/minecraft/network/chat/Component.class",
		"net/fabricmc/loader/api/FabricLoader.class", "net/neoforged/fml/ModList.class"
	)

	/** Compiler plugins found on the dev runtime classpath. Without them, code relying on one does not compile. */
	private val compilerPlugins: List<Path> by lazy {
		staticClasspath.filter { it.fileName.toString().startsWith("kotlin-serialization-compiler-plugin") }
	}

	/** Everything the running game can see: class path, module path, loader URLs, module layers, dev class dirs. */
	private val staticClasspath: List<Path> by lazy {
		val result = LinkedHashSet<Path>()
		fun add(path: Path?) {
			val p = path?.toAbsolutePath()?.normalize() ?: return
			val name = p.fileName?.toString().orEmpty()
			val skipped = name.endsWith(".jar") &&
				(name.startsWith("kotlin-compiler-") || name.startsWith("kotlin-daemon-") || "-natives-" in name || isGameJar(p))
			if (Files.exists(p) && !skipped) result.add(p)
		}
		fun add(uri: URI?) = add(
			when {
				uri == null -> null
				uri.scheme == "file" -> runCatching { Path.of(uri) }.getOrNull()
				uri.toString().startsWith("union:") -> ClassRoots.fromUnionLocation(uri.toString())
				else -> null
			}
		)
		listOf("java.class.path", "jdk.module.path", "legacyClassPath").forEach { property ->
			ClassRoots.parsePathList(System.getProperty(property)).forEach { add(it) }
		}
		val seen = HashSet<ClassLoader>()
		for (start in listOf(Thread.currentThread().contextClassLoader, javaClass.classLoader)) {
			var loader = start
			while (loader != null && seen.add(loader)) {
				(loader as? URLClassLoader)?.urLs?.forEach { add(runCatching { it.toURI() }.getOrNull()) }
				loader = loader.parent
			}
		}
		runCatching {
			for (layer in setOfNotNull(ModuleLayer.boot(), javaClass.module.layer)) {
				layer.configuration().modules().forEach { m -> m.reference().location().ifPresent { add(it) } }
			}
		}
		ClassRoots.discover().forEach { add(it) }
		result.toList()
	}
}
