package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.surface.ReloadableUiSurface
import dev.pandasystems.pandalib.ui.surface.UiReloadRegistry
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.file.Files
import java.nio.file.Path
import java.util.ServiceLoader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.reflect.KFunction
import kotlin.reflect.KFunction1
import kotlin.reflect.KFunction2
import kotlin.reflect.jvm.javaMethod

internal interface HotReloadSlotMarker

class HotReloadEngine(
	private val enabledProvider: () -> Boolean,
	private val parentClassLoader: ClassLoader = HotReloadEngine::class.java.classLoader,
	private val mainThreadExecutor: (Runnable) -> Unit = { it.run() },
	private val onReloadApplied: () -> Unit = { UiReloadRegistry.reloadAll() },
	private val debounceMs: Long = 200L,
	private val errorFallback: UiScope.(Throwable) -> Unit = { _ -> }
) {
	private val logger = System.getLogger("PandaLib-UI-HotReload")

	private val priorityRoots = CopyOnWriteArrayList<Path>()
	private val watchRoots = CopyOnWriteArrayList<Path>()
	private val reloadableClasses = ConcurrentHashMap.newKeySet<String>()
	private val reloadablePackagePrefixes = ConcurrentHashMap.newKeySet<String>()
	private val excludedClasses = ConcurrentHashMap.newKeySet<String>()
	private val excludedPackagePrefixes = ConcurrentHashMap.newKeySet<String>()
	private val pendingSourceDirectories = CopyOnWriteArrayList<Path>()
	private val registeredSlots = CopyOnWriteArrayList<SlotRecord>()

	private val generationCounter = AtomicLong(0L)
	private val loaderLock = Any()
	private val sourceHooksInitialized = AtomicBoolean(false)
	private val sourceHooks = CopyOnWriteArrayList<UiSourceHotReloadHook>()

	@Volatile
	private var activeClassLoader: ChildFirstClassLoader? = null

	/** The most recently created loader; its classes are the "previous version" for state migration. */
	private var lastClassLoader: ChildFirstClassLoader? = null

	@Volatile
	private var watchService: UiClassWatchService? = null

	@Volatile
	private var activeCompileError: Throwable? = null

	val isEnabled: Boolean
		get() = enabledProvider()

	val generation: Long
		get() = generationCounter.get()

	init {
		val configuredDirs = System.getProperty("pandalib.ui.hotreload.dirs")
		if (!configuredDirs.isNullOrBlank()) {
			for (raw in configuredDirs.split(File.pathSeparatorChar)) {
				val trimmed = raw.trim()
				if (trimmed.isNotEmpty()) {
					addWatchDirectory(Path.of(trimmed))
				}
			}
		}
		val configuredSrcDirs = System.getProperty("pandalib.ui.hotreload.srcDirs")
		if (!configuredSrcDirs.isNullOrBlank()) {
			for (raw in configuredSrcDirs.split(File.pathSeparatorChar)) {
				val trimmed = raw.trim()
				if (trimmed.isNotEmpty()) {
					addSourceDirectory(Path.of(trimmed))
				}
			}
		}
	}

	fun addWatchDirectory(path: Path) {
		val normalized = path.toAbsolutePath().normalize()
		if (!Files.isDirectory(normalized)) return
		if (watchRoots.addIfAbsent(normalized)) {
			logger.log(System.Logger.Level.DEBUG, "Watching UI hot-reload class root: {0}", normalized)
			if (isEnabled) {
				ensureWatchService()?.addRoot(normalized)
			}
		}
	}

	fun addPriorityWatchDirectory(path: Path) {
		val normalized = path.toAbsolutePath().normalize()
		if (!Files.isDirectory(normalized)) return
		if (priorityRoots.addIfAbsent(normalized)) {
			logger.log(System.Logger.Level.DEBUG, "Added priority UI hot-reload class root: {0}", normalized)
		}
	}

	fun addSourceDirectory(path: Path) {
		val normalized = path.toAbsolutePath().normalize()
		if (!Files.isDirectory(normalized)) return
		if (pendingSourceDirectories.addIfAbsent(normalized) && isEnabled) {
			ensureSourceHooks()
			for (hook in sourceHooks) {
				hook.addSourceDirectory(normalized)
			}
		}
	}

	fun addReloadableClass(className: String) {
		reloadableClasses.add(className)
	}

	fun addReloadablePackage(packageName: String) {
		val normalized = normalizePackagePrefix(packageName)
		reloadablePackagePrefixes.add(normalized)
	}

	fun excludeClass(clazz: Class<*>) {
		excludeClass(clazz.name)
	}

	fun excludeClass(className: String) {
		excludedClasses.add(className)
	}

	fun excludePackage(packageName: String) {
		val normalized = normalizePackagePrefix(packageName)
		if (normalized.isNotEmpty()) {
			excludedPackagePrefixes.add(normalized)
		}
	}

	fun registerProjectAnchor(clazz: Class<*>) {
		if (!isEnabled) return
		ensureSourceHooks()
		val root = resolveClassRoot(clazz)
		if (root != null) {
			registerClassRootWithSiblings(root, clazz.packageName)
		} else {
			logger.log(
				System.Logger.Level.WARNING,
				"Could not auto-detect the class root for {0}; hot reload will not watch it. " +
					"Call HotReloadUi.addWatchDirectory(...) and addSourceDirectory(...) manually.",
				clazz.name
			)
		}
	}

	fun reloadNow() {
		if (!isEnabled) return
		HotReloadStatus.begin()
		mainThreadExecutor(Runnable {
			synchronized(loaderLock) {
				activeClassLoader = null
				activeCompileError = null
				generationCounter.incrementAndGet()
				for (slot in registeredSlots) {
					slot.generation.incrementAndGet()
				}
			}
			onReloadApplied()
			HotReloadStatus.finish(error = false)
		})
	}

	private fun reloadTargetedClasses(changedClasses: Set<String>) {
		if (!isEnabled) return
		mainThreadExecutor(Runnable {
			val affectedSurfaces = LinkedHashSet<ReloadableUiSurface>()
			synchronized(loaderLock) {
				activeClassLoader = null
				activeCompileError = null
				generationCounter.incrementAndGet()
				for (slot in registeredSlots) {
					if (slot.matches(changedClasses)) {
						slot.generation.incrementAndGet()
						slot.collectSurfaces(affectedSurfaces)
					}
				}
			}
			if (affectedSurfaces.isNotEmpty()) {
				for (surface in affectedSurfaces) {
					surface.reloadComposition()
				}
			} else {
				onReloadApplied()
			}
			HotReloadStatus.finish(error = false)
		})
	}

	private fun reportCompileError(error: Throwable?) {
		if (!isEnabled) return
		mainThreadExecutor(Runnable {
			activeCompileError = error
			HotReloadStatus.finish(error = error != null)
			if (error != null) {
				val affectedSurfaces = LinkedHashSet<ReloadableUiSurface>()
				for (slot in registeredSlots) {
					slot.collectSurfaces(affectedSurfaces)
				}
				if (affectedSurfaces.isNotEmpty()) {
					for (surface in affectedSurfaces) {
						surface.reloadComposition()
					}
				} else {
					onReloadApplied()
				}
			}
		})
	}

	fun shutdown() {
		synchronized(loaderLock) {
			watchService?.close()
			watchService = null
			activeClassLoader = null
			activeCompileError = null
			for (hook in sourceHooks) {
				runCatching { hook.shutdown() }
			}
			sourceHooks.clear()
			sourceHooksInitialized.set(false)
		}
	}

	fun autoContent(content: UiScope.() -> Unit): UiScope.() -> Unit {
		if (!isEnabled || content is HotReloadSlotMarker) return content
		val target = LambdaTargetResolver.resolve(content, expectedUiParamCount = 1) ?: return content

		return when (target) {
			is ResolvedAutoTarget.CallableMethod -> {
				registerEntryClass(target.ownerClass)
				val ownerName = target.ownerClass.name
				val methodName = target.methodName
				val boundReceiver = target.boundReceiver
				val slotRecord = registerSlot(ownerName)
				createSlot(
					slotRecord = slotRecord,
					resolver = { loader ->
						val owner = loader.loadClass(ownerName)
						val method = findUiMethod(owner, methodName, expectedParamCount = 1)
						val receiver = resolveAutoReceiver(owner, method, boundReceiver)
						val invoker: (UiScope) -> Unit = { scope ->
							try {
								method.invoke(receiver, scope)
							} catch (e: InvocationTargetException) {
								throw e.targetException ?: e
							}
						}
						invoker
					},
					fallback = { scope -> content(scope) }
				)
			}

			is ResolvedAutoTarget.NamedClass -> {
				registerEntryClass(target.ownerClass)
				val className = target.ownerClass.name
				val slotRecord = registerSlot(className)
				createSlot(
					slotRecord = slotRecord,
					resolver = { loader ->
						val clazz = loader.loadClass(className)
						val instance = instantiateOrGetSingleton(clazz)
						when (instance) {
							is HotReloadContent -> {
								val invoker: (UiScope) -> Unit = { scope -> with(instance) { scope.render() } }
								invoker
							}
							else -> {
								@Suppress("UNCHECKED_CAST")
								val fn = instance as (UiScope) -> Unit
								fn
							}
						}
					},
					fallback = { scope -> content(scope) }
				)
			}

			is ResolvedAutoTarget.IndyLambda -> {
				registerEntryClass(target.ownerClass)
				val ownerName = target.ownerClass.name
				val slotRecord = registerSlot(ownerName)
				createSlot(
					slotRecord = slotRecord,
					resolver = { loader ->
						val owner = loader.loadClass(ownerName)
						val method = LambdaTargetResolver.findRelocatedMethod(owner, target)
							?: throw NoSuchMethodException("${owner.name}.${target.implMethodName} not found")
						val invoker = createIndyInvoker1(
							owner = owner,
							method = method,
							isStatic = target.isStatic,
							capturedValues = target.capturedValues,
							fallback = content
						)
						invoker
					},
					fallback = { scope -> content(scope) }
				)
			}
		}
	}

	fun <T> autoContainerContent(content: UiScope.(T) -> Unit): UiScope.(T) -> Unit {
		if (!isEnabled || content is HotReloadSlotMarker) return content
		val target = LambdaTargetResolver.resolve(content, expectedUiParamCount = 2) ?: return content

		return when (target) {
			is ResolvedAutoTarget.CallableMethod -> {
				registerEntryClass(target.ownerClass)
				val ownerName = target.ownerClass.name
				val methodName = target.methodName
				val boundReceiver = target.boundReceiver
				val slotRecord = registerSlot(ownerName)
				createContainerSlot(
					slotRecord = slotRecord,
					resolver = { loader ->
						val owner = loader.loadClass(ownerName)
						val method = findUiMethod(owner, methodName, expectedParamCount = 2)
						val receiver = resolveAutoReceiver(owner, method, boundReceiver)
						val invoker: (UiScope, T) -> Unit = { scope, menu ->
							try {
								method.invoke(receiver, scope, menu)
							} catch (e: InvocationTargetException) {
								throw e.targetException ?: e
							}
						}
						invoker
					},
					fallback = { scope, menu -> content(scope, menu) }
				)
			}

			is ResolvedAutoTarget.NamedClass -> {
				registerEntryClass(target.ownerClass)
				val className = target.ownerClass.name
				val slotRecord = registerSlot(className)
				createContainerSlot(
					slotRecord = slotRecord,
					resolver = { loader ->
						val clazz = loader.loadClass(className)
						val instance = instantiateOrGetSingleton(clazz)
						when (instance) {
							is HotReloadContainerContent<*> -> {
								@Suppress("UNCHECKED_CAST")
								val typed = instance as HotReloadContainerContent<T>
								val invoker: (UiScope, T) -> Unit = { scope, menu -> with(typed) { scope.render(menu) } }
								invoker
							}
							else -> {
								@Suppress("UNCHECKED_CAST")
								val fn = instance as (UiScope, T) -> Unit
								fn
							}
						}
					},
					fallback = { scope, menu -> content(scope, menu) }
				)
			}

			is ResolvedAutoTarget.IndyLambda -> {
				registerEntryClass(target.ownerClass)
				val ownerName = target.ownerClass.name
				val slotRecord = registerSlot(ownerName)
				createContainerSlot(
					slotRecord = slotRecord,
					resolver = { loader ->
						val owner = loader.loadClass(ownerName)
						val method = LambdaTargetResolver.findRelocatedMethod(owner, target)
							?: throw NoSuchMethodException("${owner.name}.${target.implMethodName} not found")
						val invoker = createIndyInvoker2(
							owner = owner,
							method = method,
							isStatic = target.isStatic,
							capturedValues = target.capturedValues,
							fallback = content
						)
						invoker
					},
					fallback = { scope, menu -> content(scope, menu) }
				)
			}
		}
	}

	fun content(contentClass: Class<out HotReloadContent>): UiScope.() -> Unit {
		registerEntryClass(contentClass)
		val className = contentClass.name
		val slotRecord = registerSlot(className)
		return createSlot(
			slotRecord = slotRecord,
			resolver = { loader ->
				val clazz = loader.loadClass(className)
				val instance = clazz.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
				val typed = instance as HotReloadContent
				val invoker: (UiScope) -> Unit = { scope -> with(typed) { scope.render() } }
				invoker
			},
			fallback = { scope ->
				val instance = contentClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
				with(instance) { scope.render() }
			}
		)
	}

	fun content(function: KFunction1<UiScope, Unit>): UiScope.() -> Unit {
		val target = resolveFunctionTarget(function, expectedParamCount = 1)
			?: return { function.invoke(this) }
		registerEntryClass(target.declaringClass)
		val ownerName = target.declaringClass.name
		val methodName = target.methodName
		val slotRecord = registerSlot(ownerName)
		return createSlot(
			slotRecord = slotRecord,
			resolver = { loader ->
				val owner = loader.loadClass(ownerName)
				val method = findUiMethod(owner, methodName, expectedParamCount = 1)
				val receiver = resolveMethodReceiver(owner, method)
				val invoker: (UiScope) -> Unit = { scope ->
					try {
						method.invoke(receiver, scope)
					} catch (e: InvocationTargetException) {
						throw e.targetException ?: e
					}
				}
				invoker
			},
			fallback = { scope -> function.invoke(scope) }
		)
	}

	fun content(ownerClassName: String, methodName: String): UiScope.() -> Unit {
		val initialClass = runCatching { parentClassLoader.loadClass(ownerClassName) }.getOrNull()
		if (initialClass != null) {
			registerEntryClass(initialClass)
		} else {
			addReloadableClass(ownerClassName)
			val lastDot = ownerClassName.lastIndexOf('.')
			if (lastDot > 0) {
				addReloadablePackage(ownerClassName.substring(0, lastDot))
			}
		}
		val slotRecord = registerSlot(ownerClassName)
		return createSlot(
			slotRecord = slotRecord,
			resolver = { loader ->
				val owner = loader.loadClass(ownerClassName)
				val method = findUiMethod(owner, methodName, expectedParamCount = 1)
				val receiver = resolveMethodReceiver(owner, method)
				val invoker: (UiScope) -> Unit = { scope ->
					try {
						method.invoke(receiver, scope)
					} catch (e: InvocationTargetException) {
						throw e.targetException ?: e
					}
				}
				invoker
			},
			fallback = { scope ->
				val owner = parentClassLoader.loadClass(ownerClassName)
				val method = findUiMethod(owner, methodName, expectedParamCount = 1)
				val receiver = resolveMethodReceiver(owner, method)
				try {
					method.invoke(receiver, scope)
				} catch (e: InvocationTargetException) {
					throw e.targetException ?: e
				}
			}
		)
	}

	fun <T> containerContent(contentClass: Class<out HotReloadContainerContent<T>>): UiScope.(T) -> Unit {
		registerEntryClass(contentClass)
		val className = contentClass.name
		val slotRecord = registerSlot(className)
		return createContainerSlot(
			slotRecord = slotRecord,
			resolver = { loader ->
				val clazz = loader.loadClass(className)
				val instance = clazz.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
				@Suppress("UNCHECKED_CAST")
				val typed = instance as HotReloadContainerContent<T>
				val invoker: (UiScope, T) -> Unit = { scope, menu -> with(typed) { scope.render(menu) } }
				invoker
			},
			fallback = { scope, menu ->
				val instance = contentClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
				with(instance) { scope.render(menu) }
			}
		)
	}

	fun <T> containerContent(function: KFunction2<UiScope, T, Unit>): UiScope.(T) -> Unit {
		val target = resolveFunctionTarget(function, expectedParamCount = 2)
			?: return { menu -> function.invoke(this, menu) }
		registerEntryClass(target.declaringClass)
		val ownerName = target.declaringClass.name
		val methodName = target.methodName
		val slotRecord = registerSlot(ownerName)
		return createContainerSlot(
			slotRecord = slotRecord,
			resolver = { loader ->
				val owner = loader.loadClass(ownerName)
				val method = findUiMethod(owner, methodName, expectedParamCount = 2)
				val receiver = resolveMethodReceiver(owner, method)
				val invoker: (UiScope, T) -> Unit = { scope, menu ->
					try {
						method.invoke(receiver, scope, menu)
					} catch (e: InvocationTargetException) {
						throw e.targetException ?: e
					}
				}
				invoker
			},
			fallback = { scope, menu -> function.invoke(scope, menu) }
		)
	}

	private fun createIndyInvoker1(
		owner: Class<*>,
		method: Method,
		isStatic: Boolean,
		capturedValues: Array<Any?>,
		fallback: UiScope.() -> Unit
	): (UiScope) -> Unit {
		val receiver: Any?
		val extraArgs: Array<Any?>
		if (isStatic) {
			receiver = null
			extraArgs = capturedValues
		} else {
			val rawReceiver = capturedValues.firstOrNull()
			receiver = resolveAutoReceiver(owner, method, rawReceiver)
			extraArgs = if (capturedValues.size > 1) {
				capturedValues.copyOfRange(1, capturedValues.size)
			} else {
				emptyArray()
			}
		}

		for (i in extraArgs.indices) {
			if (!isParameterCompatible(method.parameterTypes[i], extraArgs[i])) {
				logger.log(
					System.Logger.Level.WARNING,
					"Captured argument {0} ({1}) for {2}.{3} could not cross reload classloader boundary; falling back to original lambda",
					i,
					extraArgs[i]?.javaClass?.name ?: "null",
					owner.name,
					method.name
				)
				return fallback
			}
		}

		return { scope ->
			val args = Array<Any?>(extraArgs.size + 1) { idx ->
				if (idx < extraArgs.size) extraArgs[idx] else scope
			}
			try {
				method.invoke(receiver, *args)
			} catch (e: InvocationTargetException) {
				throw e.targetException ?: e
			}
		}
	}

	private fun <T> createIndyInvoker2(
		owner: Class<*>,
		method: Method,
		isStatic: Boolean,
		capturedValues: Array<Any?>,
		fallback: UiScope.(T) -> Unit
	): (UiScope, T) -> Unit {
		val receiver: Any?
		val extraArgs: Array<Any?>
		if (isStatic) {
			receiver = null
			extraArgs = capturedValues
		} else {
			val rawReceiver = capturedValues.firstOrNull()
			receiver = resolveAutoReceiver(owner, method, rawReceiver)
			extraArgs = if (capturedValues.size > 1) {
				capturedValues.copyOfRange(1, capturedValues.size)
			} else {
				emptyArray()
			}
		}

		for (i in extraArgs.indices) {
			if (!isParameterCompatible(method.parameterTypes[i], extraArgs[i])) {
				logger.log(
					System.Logger.Level.WARNING,
					"Captured argument {0} ({1}) for {2}.{3} could not cross reload classloader boundary; falling back to original lambda",
					i,
					extraArgs[i]?.javaClass?.name ?: "null",
					owner.name,
					method.name
				)
				return fallback
			}
		}

		return { scope, menu ->
			val args = Array<Any?>(extraArgs.size + 2) { idx ->
				when {
					idx < extraArgs.size -> extraArgs[idx]
					idx == extraArgs.size -> scope
					else -> menu
				}
			}
			try {
				method.invoke(receiver, *args)
			} catch (e: InvocationTargetException) {
				throw e.targetException ?: e
			}
		}
	}

	private fun createSlot(
		slotRecord: SlotRecord,
		resolver: (ClassLoader) -> ((UiScope) -> Unit),
		fallback: (UiScope) -> Unit
	): UiScope.() -> Unit {
		return object : Function1<UiScope, Unit>, HotReloadSlotMarker {
			private var cachedGeneration = -1L
			private var cachedLoader: ChildFirstClassLoader? = null
			private var cachedInvoker: ((UiScope) -> Unit)? = null
			private var loadError: Throwable? = null

			override fun invoke(scope: UiScope) {
				if (!isEnabled) {
					fallback(scope)
					return
				}

				UiReloadRegistry.currentComposingSurface()?.let { slotRecord.bindSurface(it) }

				val compileError = activeCompileError
				if (compileError != null) {
					scope.errorFallback(compileError)
					return
				}

				val currentGen = slotRecord.generation.get()
				if (cachedGeneration != currentGen || (cachedInvoker == null && loadError == null)) {
					val loader = getOrCreateClassLoader()
					if (loader != null) {
						slotRecord.touchedClasses.clear()
						try {
							cachedInvoker = loader.trackLoads(slotRecord.touchedClasses) {
								resolver(loader)
							}
							cachedLoader = loader
							cachedGeneration = currentGen
							loadError = null
						} catch (t: Throwable) {
							logger.log(System.Logger.Level.ERROR, "Failed to load hot-reloaded UI content", t)
							loadError = t
							cachedLoader = loader
							cachedGeneration = currentGen
						}
					} else {
						cachedInvoker = fallback
						cachedLoader = null
						cachedGeneration = currentGen
						loadError = null
					}
				}

				val activeError = loadError
				if (activeError != null) {
					scope.errorFallback(activeError)
					return
				}

				val invoker = cachedInvoker ?: fallback
				try {
					val loader = cachedLoader
					if (loader != null) {
						loader.trackLoads(slotRecord.touchedClasses) {
							invoker(scope)
						}
					} else {
						invoker(scope)
					}
				} catch (t: Throwable) {
					logger.log(System.Logger.Level.ERROR, "Error rendering hot-reloaded UI content", t)
					scope.errorFallback(t)
				}
			}
		}
	}

	private fun <T> createContainerSlot(
		slotRecord: SlotRecord,
		resolver: (ClassLoader) -> ((UiScope, T) -> Unit),
		fallback: (UiScope, T) -> Unit
	): UiScope.(T) -> Unit {
		return object : Function2<UiScope, T, Unit>, HotReloadSlotMarker {
			private var cachedGeneration = -1L
			private var cachedLoader: ChildFirstClassLoader? = null
			private var cachedInvoker: ((UiScope, T) -> Unit)? = null
			private var loadError: Throwable? = null

			override fun invoke(scope: UiScope, menu: T) {
				if (!isEnabled) {
					fallback(scope, menu)
					return
				}

				UiReloadRegistry.currentComposingSurface()?.let { slotRecord.bindSurface(it) }

				val compileError = activeCompileError
				if (compileError != null) {
					scope.errorFallback(compileError)
					return
				}

				val currentGen = slotRecord.generation.get()
				if (cachedGeneration != currentGen || (cachedInvoker == null && loadError == null)) {
					val loader = getOrCreateClassLoader()
					if (loader != null) {
						slotRecord.touchedClasses.clear()
						try {
							cachedInvoker = loader.trackLoads(slotRecord.touchedClasses) {
								resolver(loader)
							}
							cachedLoader = loader
							cachedGeneration = currentGen
							loadError = null
						} catch (t: Throwable) {
							logger.log(System.Logger.Level.ERROR, "Failed to load hot-reloaded container UI content", t)
							loadError = t
							cachedLoader = loader
							cachedGeneration = currentGen
						}
					} else {
						cachedInvoker = fallback
						cachedLoader = null
						cachedGeneration = currentGen
						loadError = null
					}
				}

				val activeError = loadError
				if (activeError != null) {
					scope.errorFallback(activeError)
					return
				}

				val invoker = cachedInvoker ?: fallback
				try {
					val loader = cachedLoader
					if (loader != null) {
						loader.trackLoads(slotRecord.touchedClasses) {
							invoker(scope, menu)
						}
					} else {
						invoker(scope, menu)
					}
				} catch (t: Throwable) {
					logger.log(System.Logger.Level.ERROR, "Error rendering hot-reloaded container UI content", t)
					scope.errorFallback(t)
				}
			}
		}
	}

	private fun registerSlot(entryClassName: String): SlotRecord {
		val lastDot = entryClassName.lastIndexOf('.')
		val packagePrefix = if (lastDot > 0) entryClassName.substring(0, lastDot + 1) else ""
		return SlotRecord(entryClassName, packagePrefix).also { registeredSlots.add(it) }
	}

	private fun registerEntryClass(clazz: Class<*>, addPackage: Boolean = true) {
		addReloadableClass(clazz.name)
		if (addPackage && clazz.packageName.isNotEmpty()) {
			addReloadablePackage(clazz.packageName)
		}
		if (!isEnabled) return
		ensureSourceHooks()
		val root = resolveClassRoot(clazz)
		if (root != null) {
			registerClassRootWithSiblings(root, clazz.packageName)
		} else {
			logger.log(
				System.Logger.Level.DEBUG,
				"Could not auto-detect class root directory for {0}; call HotReloadUi.addWatchDirectory(...) if needed.",
				clazz.name
			)
		}
	}

	private fun registerClassRootWithSiblings(root: Path, entryPackage: String) {
		addWatchDirectory(root)
		for (hook in sourceHooks) {
			hook.registerClassRoot(root, entryPackage)
		}
		for (sibling in discoverSiblingClassRoots(root)) {
			addWatchDirectory(sibling)
			for (hook in sourceHooks) {
				hook.registerClassRoot(sibling, entryPackage)
			}
		}
	}

	private fun discoverSiblingClassRoots(root: Path): List<Path> {
		val langDir = root.parent ?: return emptyList()
		val classesDir = langDir.parent ?: return emptyList()
		if (classesDir.fileName?.toString() != "classes") return emptyList()
		val sourceSet = root.fileName?.toString() ?: return emptyList()
		val result = ArrayList<Path>()
		for (lang in listOf("kotlin", "java")) {
			val candidate = classesDir.resolve(lang).resolve(sourceSet)
			if (candidate != root && Files.isDirectory(candidate)) {
				result.add(candidate.toAbsolutePath().normalize())
			}
		}
		return result
	}

	private fun ensureSourceHooks() {
		if (!isEnabled || !sourceHooksInitialized.compareAndSet(false, true)) return
		val context = object : UiSourceHotReloadContext {
			override fun addPriorityClassRoot(path: Path) {
				addPriorityWatchDirectory(path)
			}

			override fun getWatchClassRoots(): List<Path> = watchRoots.toList()

			override fun getExcludedClasses(): Set<String> = excludedClasses.toSet()

			override fun onCompiledClasses(changedClasses: Set<String>) {
				if (changedClasses.isEmpty()) {
					reloadNow()
				} else {
					reloadTargetedClasses(changedClasses)
				}
			}

			override fun onCompileStarted() {
				HotReloadStatus.begin()
			}

			override fun onCompileError(error: Throwable?) {
				reportCompileError(error)
			}
		}

		// Source hot reload needs the Kotlin compiler, which is an optional dev-only dependency.
		val compilerVisible = isSourceCompilerAvailable(parentClassLoader) ||
			isSourceCompilerAvailable(Thread.currentThread().contextClassLoader)
		if (!compilerVisible) {
			logger.log(
				System.Logger.Level.WARNING,
				"kotlin-compiler-embeddable is not visible to PandaLib UI; source hot reload (compile on save) is disabled. " +
					"Add it to your dev runtime classpath to enable it."
			)
			return
		}

		// Instantiate the built-in hook directly (no ServiceLoader: module/classloader layouts such as
		// NeoForge's can hide META-INF/services). Extra hooks can still be provided through ServiceLoader.
		val hooks = ArrayList<UiSourceHotReloadHook>()
		runCatching { hooks.add(dev.pandasystems.pandalib.ui.hotreload.source.SourceHotReloadHook()) }
			.onFailure { err -> logger.log(System.Logger.Level.WARNING, "Failed to create source hot reload hook", err) }
		runCatching {
			for (extra in ServiceLoader.load(UiSourceHotReloadHook::class.java, parentClassLoader)) {
				if (hooks.none { it::class.java == extra::class.java }) hooks.add(extra)
			}
		}
		for (hook in hooks) {
			runCatching {
				hook.initialize(context)
				for (dir in pendingSourceDirectories) {
					hook.addSourceDirectory(dir)
				}
				for (root in watchRoots) {
					hook.registerClassRoot(root, "")
				}
				sourceHooks.add(hook)
			}.onFailure { err ->
				logger.log(System.Logger.Level.WARNING, "Failed to initialize UiSourceHotReloadHook ${hook::class.java.name}", err)
			}
		}
	}

	internal fun classLoaderForTest(): ChildFirstClassLoader? = getOrCreateClassLoader()

	/**
	 * Whether a `remember`ed value can be handed to the next composition after a reload. Values whose class
	 * gets reloaded (user classes, lambdas) would be a different class in the new loader, so they are dropped
	 * and recomputed; everything else (strings, numbers, UI state holders, library and non-reloaded classes)
	 * is kept.
	 */
	fun isRememberedValueTransferable(value: Any?): Boolean =
		isTransferable(value, java.util.IdentityHashMap(), 0)

	private fun isTransferable(value: Any?, visited: java.util.IdentityHashMap<Any, Boolean>, depth: Int): Boolean {
		if (value == null) return true
		if (depth > 8 || visited.put(value, true) != null) return true
		if (isReloadedClass(value.javaClass)) return false
		return when (value) {
			is dev.pandasystems.pandalib.ui.state.MutableState<*> -> isTransferable(value.value, visited, depth + 1)
			is dev.pandasystems.pandalib.ui.state.State<*> -> false
			is Collection<*> -> value.asSequence().take(5_000).all { isTransferable(it, visited, depth + 1) }
			is Map<*, *> -> value.entries.asSequence().take(5_000).all {
				isTransferable(it.key, visited, depth + 1) && isTransferable(it.value, visited, depth + 1)
			}
			is Array<*> -> value.asSequence().take(5_000).all { isTransferable(it, visited, depth + 1) }
			else -> true
		}
	}

	private fun isReloadedClass(clazz: Class<*>): Boolean {
		if (clazz.classLoader is ChildFirstClassLoader) return true
		val name = clazz.name
		if (ChildFirstClassLoader.isSystemExcluded(name)) return false
		if (name in excludedClasses || excludedPackagePrefixes.any { name.startsWith(it) }) return false
		if (name in reloadableClasses || reloadablePackagePrefixes.any { it.isEmpty() || name.startsWith(it) }) return true
		val relative = name.replace('.', '/') + ".class"
		return priorityRoots.any { Files.isRegularFile(it.resolve(relative)) }
	}

	private fun getOrCreateClassLoader(): ChildFirstClassLoader? {
		if (watchRoots.isEmpty() && priorityRoots.isEmpty()) return null
		activeClassLoader?.let { return it }
		synchronized(loaderLock) {
			activeClassLoader?.let { return it }
			if (watchRoots.isNotEmpty()) {
				ensureWatchService()
			}
			val created = ChildFirstClassLoader(
				priorityRoots = priorityRoots.toList(),
				watchRoots = watchRoots.toList(),
				parent = parentClassLoader,
				reloadableClasses = reloadableClasses.toSet(),
				reloadablePackagePrefixes = reloadablePackagePrefixes.toSet(),
				excludedClasses = excludedClasses.toSet(),
				excludedPackagePrefixes = excludedPackagePrefixes.toSet(),
				inheritedClasses = lastClassLoader?.knownClasses().orEmpty()
			)
			lastClassLoader = created
			activeClassLoader = created
			return created
		}
	}

	private fun ensureWatchService(): UiClassWatchService? {
		if (!isEnabled) return null
		watchService?.let { return it }
		synchronized(loaderLock) {
			watchService?.let { return it }
			val watcher = UiClassWatchService(debounceMs = debounceMs) {
				reloadNow()
			}
			for (root in watchRoots) {
				watcher.addRoot(root)
			}
			watchService = watcher
			return watcher
		}
	}

	private fun normalizePackagePrefix(packageName: String): String {
		val trimmed = packageName.trim()
		if (trimmed.isEmpty()) return ""
		return if (trimmed.endsWith('.')) trimmed else "$trimmed."
	}

	private fun resolveFunctionTarget(function: KFunction<*>, expectedParamCount: Int): FunctionTarget? {
		val javaMethod = runCatching { function.javaMethod }.getOrNull()
		if (javaMethod != null && javaMethod.parameterCount == expectedParamCount) {
			return FunctionTarget(javaMethod.declaringClass, javaMethod.name)
		}
		val ref = function as? CallableReference
		val ownerClass = (ref?.owner as? ClassBasedDeclarationContainer)?.jClass
		if (ownerClass != null) {
			return FunctionTarget(ownerClass, ref.name)
		}
		return null
	}

	private fun findUiMethod(owner: Class<*>, methodName: String, expectedParamCount: Int): Method {
		val candidates = owner.declaredMethods.filter { method ->
			method.name == methodName &&
				method.parameterCount == expectedParamCount &&
				method.parameterTypes[0] == UiScope::class.java
		}
		val match = candidates.firstOrNull()
			?: throw NoSuchMethodException("${owner.name}.$methodName(UiScope, ...) not found")
		match.isAccessible = true
		return match
	}

	private fun resolveMethodReceiver(owner: Class<*>, method: Method): Any? {
		if (Modifier.isStatic(method.modifiers)) return null
		return instantiateOrGetSingleton(owner)
	}

	private fun resolveAutoReceiver(owner: Class<*>, method: Method, originalReceiver: Any?): Any? {
		if (Modifier.isStatic(method.modifiers)) return null
		if (originalReceiver != null && owner.isInstance(originalReceiver)) {
			return originalReceiver
		}
		return instantiateOrGetSingleton(owner)
	}

	private fun instantiateOrGetSingleton(owner: Class<*>): Any {
		val instanceField = runCatching { owner.getDeclaredField("INSTANCE") }.getOrNull()
		if (instanceField != null && Modifier.isStatic(instanceField.modifiers)) {
			instanceField.isAccessible = true
			return instanceField.get(null)
		}
		val ctor = owner.getDeclaredConstructor()
		ctor.isAccessible = true
		return ctor.newInstance()
	}

	private fun isParameterCompatible(paramType: Class<*>, value: Any?): Boolean {
		if (value == null) return !paramType.isPrimitive
		if (!paramType.isPrimitive) return paramType.isInstance(value)
		return when (paramType) {
			java.lang.Boolean.TYPE -> value is Boolean
			java.lang.Byte.TYPE -> value is Byte
			java.lang.Short.TYPE -> value is Short
			java.lang.Character.TYPE -> value is Char
			java.lang.Integer.TYPE -> value is Int
			java.lang.Long.TYPE -> value is Long
			java.lang.Float.TYPE -> value is Float
			java.lang.Double.TYPE -> value is Double
			else -> false
		}
	}

	private data class FunctionTarget(
		val declaringClass: Class<*>,
		val methodName: String
	)

	private class SlotRecord(
		private val entryClassName: String,
		private val packagePrefix: String
	) {
		val generation = AtomicLong(0L)
		val touchedClasses = ConcurrentHashMap.newKeySet<String>()
		private val boundSurfaces = CopyOnWriteArrayList<WeakReference<ReloadableUiSurface>>()

		fun bindSurface(surface: ReloadableUiSurface) {
			boundSurfaces.removeIf { it.get() == null }
			if (boundSurfaces.none { it.get() === surface }) {
				boundSurfaces.add(WeakReference(surface))
			}
		}

		fun matches(changedClasses: Set<String>): Boolean {
			if (entryClassName in changedClasses) return true
			if (touchedClasses.isNotEmpty()) {
				return changedClasses.any { it in touchedClasses }
			}
			if (packagePrefix.isNotEmpty() && changedClasses.any { it.startsWith(packagePrefix) }) return true
			return false
		}

		fun collectSurfaces(target: MutableSet<ReloadableUiSurface>) {
			for (ref in boundSurfaces) {
				val s = ref.get()
				if (s == null) {
					boundSurfaces.remove(ref)
				} else {
					target.add(s)
				}
			}
		}
	}

	internal companion object {
		private const val SOURCE_COMPILER_CLASS = "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler"

		fun isSourceCompilerAvailable(loader: ClassLoader?): Boolean =
			runCatching { Class.forName(SOURCE_COMPILER_CLASS, false, loader) }.isSuccess

		fun resolveClassRoot(clazz: Class<*>): Path? {
			val location = clazz.protectionDomain?.codeSource?.location
			if (location != null) {
				val raw = location.toString()
				val fromLocation = when {
					location.protocol == "file" -> runCatching { Path.of(location.toURI()) }.getOrNull()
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
				// Composite mod roots (e.g. NeoForge) report one code source for several class dirs, so only
				// trust it if the class file is really below it.
				val classRelative = clazz.name.replace('.', '/') + ".class"
				if (fromLocation != null && Files.isDirectory(fromLocation) && Files.exists(fromLocation.resolve(classRelative))) {
					return fromLocation.toAbsolutePath().normalize()
				}
			}

			val resourceName = clazz.name.replace('.', '/') + ".class"
			val resourceUrl = clazz.classLoader?.getResource(resourceName)
			if (resourceUrl != null && resourceUrl.protocol == "union") {
				// union:/C:/path/to/classes%23123!/pkg/Name.class  ->  C:/path/to/classes
				val rootText = resourceUrl.toString().removePrefix("union:")
					.substringBefore('!').substringBefore("%23").substringBefore('#')
				val decoded = runCatching { java.net.URLDecoder.decode(rootText.replace("+", "%2B"), Charsets.UTF_8) }.getOrDefault(rootText)
				val normalizedText = if (decoded.length > 2 && decoded[0] == '/' && decoded[2] == ':') decoded.substring(1) else decoded
				val unionRoot = runCatching { Path.of(normalizedText) }.getOrNull()
				if (unionRoot != null && Files.exists(unionRoot.resolve(resourceName))) {
					return unionRoot.toAbsolutePath().normalize()
				}
			}
			if (resourceUrl != null && resourceUrl.protocol == "file") {
				val classFilePath = runCatching { Path.of(resourceUrl.toURI()) }.getOrNull() ?: return null
				val segments = resourceName.count { it == '/' }
				var root: Path? = classFilePath.parent
				repeat(segments) {
					root = root?.parent
				}
				val resolvedRoot = root
				if (resolvedRoot != null && Files.isDirectory(resolvedRoot)) {
					return resolvedRoot.toAbsolutePath().normalize()
				}
			}

			return null
		}
	}
}
