package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.core.platform.MinecraftRuntime
import dev.pandasystems.pandalib.ui.dev.DevState
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.state.MutableState
import dev.pandasystems.pandalib.ui.state.State
import dev.pandasystems.pandalib.ui.surface.UiReloadRegistry
import net.minecraft.client.Minecraft
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.file.Path
import java.util.IdentityHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer

/**
 * Dev-only UI hot reload: save a `.kt` file and the open UI is rebuilt from the freshly compiled code.
 *
 * It watches the sources next to the anchor class given to [init], compiles changed files of the whitelisted
 * packages (`-Dpandalib.ui.dev.packages`, [include], or else the `ui` package next to the anchor) in-process with the
 * embedded Kotlin compiler (add `kotlin-compiler-embeddable` to your dev runtime), and loads the result in a new
 * [ReloadLoader]. Screens and HUDs resolve their content through the newest loader on every rebuild. That works for
 * function references, e.g. `ComposableScreen(title, content = UiScope::MyContent)`, and for lambdas compiled with
 * `-Xlambdas=class`. Other lambdas cannot be found again and are left as they are.
 *
 * It is dormant unless this is a development environment **and** [init] was called (or
 * `-Dpandalib.ui.dev=true`): nothing is watched, wrapped or compiled otherwise.
 */
object HotReloadUi {
	private val logger = System.getLogger("PandaLib-UI-HotReload")

	@Volatile
	private var enabled = false

	/** The newest loader, or null while the original (as-built) classes are still current. */
	@Volatile
	private var loader: ClassLoader? = null

	/** Source directories being watched; also where the inspector looks up files. */
	@Volatile
	internal var sourceDirs: List<Path> = emptyList()
		private set

	private val anchors = CopyOnWriteArrayList<Class<*>>()
	private val included = CopyOnWriteArrayList(ReloadPackages.parse(System.getProperty(ReloadPackages.PROPERTY)))

	/** The packages that are hot reloaded; see [ReloadPackages]. */
	private val packages: List<String>
		get() = included.ifEmpty { ReloadPackages.defaultFor(anchors) }
	private var reloader: SourceReloader? = null

	/** Runs a task on the render thread. Replaceable so tests don't need Minecraft. */
	internal var mainThread: (Runnable) -> Unit = { task ->
		val mc = Minecraft.getInstance()
		if (mc.isSameThread) task.run() else mc.execute(task)
	}

	@JvmStatic
	val isEnabled: Boolean
		get() = enabled

	init {
		if (System.getProperty("pandalib.ui.dev").toBoolean()) enable()
	}

	/** Uses the calling class as the anchor. */
	@JvmStatic
	fun init() {
		val caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk { frames ->
			frames.map { it.declaringClass }.filter { it != HotReloadUi::class.java }.findFirst().orElse(null)
		}
		if (caller != null) anchors.add(caller)
		enable()
	}

	/** [anchor] is any class of your mod; its compiled-class directory and the sources next to it are watched. */
	@JvmStatic
	fun init(anchor: Class<*>) {
		anchors.add(anchor)
		enable()
	}

	/**
	 * Adds a package (with its subpackages) to the hot reload whitelist. Call it before creating the UI.
	 * State in classes outside the whitelist, such as `object`s, survives a reload.
	 */
	@JvmStatic
	fun include(packageName: String) {
		included.addAllAbsent(ReloadPackages.parse(packageName))
	}

	/** Recompiles all sources and rebuilds the open UI. Use it if an edit was missed. */
	@JvmStatic
	fun reloadNow() {
		reloader?.reloadAll()
	}

	@JvmStatic
	@Synchronized
	fun shutdown() {
		enabled = false
		reloader?.close()
		reloader = null
		loader = null
	}

	@Synchronized
	private fun enable() {
		if (!runCatching { MinecraftRuntime.isDevelopmentEnvironment }.getOrDefault(false)) return
		enabled = true
		reloader?.close()
		reloader = null
		val roots = (anchors.mapNotNull(ClassRoots::resolveClassRoot) + ClassRoots.parsePathList(System.getProperty(ClassRoots.CLASS_DIRS_PROPERTY))).distinct()
		val sources = ClassRoots.sourceDirectories(roots)
		sourceDirs = sources
		when {
			sources.isEmpty() ->
				logger.log(System.Logger.Level.INFO, "UI dev tools are on, but no source directories were found. Pass an anchor class to init(), or set -D${ClassRoots.SOURCE_DIRS_PROPERTY}=...")
			!KotlinSourceCompiler.isAvailable() ->
				logger.log(System.Logger.Level.INFO, "UI dev tools are on, but kotlin-compiler-embeddable is not on the runtime classpath, so source hot reload is off.")
			else -> reloader = SourceReloader(
				roots = roots,
				sourceDirs = sources,
				parent = anchors.firstOrNull()?.classLoader ?: HotReloadUi::class.java.classLoader,
				packages = { packages },
				autoReload = { DevState.autoReload },
				onResult = ::onResult
			).also { logger.log(System.Logger.Level.INFO, "UI hot reload is on for packages: ${packages.joinToString()}") }
		}
	}

	private fun onResult(newLoader: ClassLoader?, error: Throwable?) {
		mainThread(Runnable {
			try {
				if (newLoader != null) {
					loader = newLoader
					HotReloadStatus.clearError()
					UiReloadRegistry.restartAll(keepState = true)
				} else if (error != null) {
					HotReloadStatus.reportError(error)
					logger.log(System.Logger.Level.WARNING, "UI hot reload failed: ${if (error is CompileError) "" else error::class.simpleName + ": "}${error.message}")
				}
			} finally {
				HotReloadStatus.finish()
			}
		})
	}

	// --- Resolving content through the newest loader ---

	/** Content that resolves through the newest loader. Returns [content] itself when it cannot be reloaded. */
	internal fun reloadable(content: UiScope.() -> Unit): UiScope.() -> Unit {
		if (!enabled) return content
		if (ReloadableLambda.isSupported(content)) return reloadableLambda(content)?.let { newest -> { newest()(this) } } ?: content
		val target = Target.of(content) ?: return content
		return { target.invoke(this) }
	}

	internal fun <T> reloadable(content: UiScope.(T) -> Unit): UiScope.(T) -> Unit {
		if (!enabled) return content
		if (ReloadableLambda.isSupported(content)) return reloadableLambda(content)?.let { newest -> { arg -> newest()(this, arg) } } ?: content
		val target = Target.of(content) ?: return content
		return { arg -> target.invoke(this, arg) }
	}

	/** Supplies the newest version of the lambda [original], or null if its class is not hot reloaded. */
	private fun <F : Any> reloadableLambda(original: F): (() -> F)? {
		val name = original.javaClass.name
		if (!isReloaded(name, "lambda $name")) return null
		var cached: Pair<ClassLoader, F>? = null
		return {
			val current = loader
			if (current == null) original
			else cached?.takeIf { it.first === current }?.second
				?: @Suppress("UNCHECKED_CAST") (ReloadableLambda.recreate(current.loadClass(name), original) as F)
					.also { cached = current to it }
		}
	}

	private fun isReloaded(className: String, description: String): Boolean {
		if (ReloadPackages.includesClass(packages, className)) return true
		logger.log(System.Logger.Level.INFO, "UI content $description is outside the hot reload packages (${packages.joinToString()}), so it is not reloaded.")
		return false
	}

	private class Target(val original: Class<*>, val name: String, val receiver: Any?) {
		private var cached: Pair<ClassLoader?, Method>? = null

		fun invoke(vararg args: Any?) {
			val current = loader
			val method = cached?.takeIf { it.first === current }?.second ?: resolve(current, args.size).also { cached = current to it }
			val self = if (Modifier.isStatic(method.modifiers)) null else instanceOf(method.declaringClass)
			try {
				method.invoke(self, *args)
			} catch (e: InvocationTargetException) {
				throw e.targetException ?: e
			}
		}

		private fun resolve(current: ClassLoader?, argc: Int): Method {
			val owner = if (current == null) original else current.loadClass(original.name)
			return (owner.declaredMethods.firstOrNull { it.name == name && it.parameterCount == argc }
				?: throw NoSuchMethodException("${owner.name}.$name")).apply { isAccessible = true }
		}

		/** An `object`'s instance in the (possibly reloaded) owner class; a bound receiver of another kind is kept. */
		private fun instanceOf(owner: Class<*>): Any? =
			runCatching { owner.getField("INSTANCE").get(null) }.getOrDefault(receiver)

		companion object {
			fun of(function: Any): Target? {
				val ref = function as? CallableReference
				val owner = (ref?.owner as? ClassBasedDeclarationContainer)?.jClass
				if (ref == null || owner == null) {
					logger.log(System.Logger.Level.INFO, "UI content cannot be hot reloaded. Compile your mod with -Xlambdas=class, or pass a function reference such as UiScope::MyContent.")
					return null
				}
				val bound = ref.boundReceiver.takeIf { it !== CallableReference.NO_RECEIVER }
				if (!isReloaded(owner.name, "${owner.name}.${ref.name}")) return null
				return Target(owner, ref.name, bound)
			}
		}
	}

	/**
	 * Whether a `remember`ed value can be handed to the rebuilt composition. Anything whose class was loaded by a
	 * [ReloadLoader] would be a different class now, so it is dropped and recomputed.
	 */
	internal fun isTransferable(value: Any?): Boolean = isTransferable(value, 0, IdentityHashMap())

	private fun isTransferable(value: Any?, depth: Int, seen: IdentityHashMap<Any, Boolean>): Boolean {
		if (value == null || depth > 8 || seen.put(value, true) != null) return true
		if (value.javaClass.classLoader is ReloadLoader) return false
		return when (value) {
			is MutableState<*> -> isTransferable(value.value, depth + 1, seen)
			is State<*> -> false
			is Collection<*> -> value.asSequence().take(1000).all { isTransferable(it, depth + 1, seen) }
			is Map<*, *> -> value.entries.asSequence().take(1000).all {
				isTransferable(it.key, depth + 1, seen) && isTransferable(it.value, depth + 1, seen)
			}
			is Array<*> -> value.asSequence().take(1000).all { isTransferable(it, depth + 1, seen) }
			else -> true
		}
	}
}
