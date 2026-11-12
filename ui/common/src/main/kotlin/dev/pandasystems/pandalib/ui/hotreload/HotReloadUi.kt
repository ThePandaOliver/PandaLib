package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.border
import dev.pandasystems.pandalib.ui.modifier.fillMaxSize
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.surface.ComposableContainerScreen
import dev.pandasystems.pandalib.ui.surface.ComposableScreen
import dev.pandasystems.pandalib.ui.surface.HudAnchor
import dev.pandasystems.pandalib.ui.surface.HudOverlayRegistry
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.core.platform.MinecraftRuntime
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu
import java.nio.file.Path
import java.util.ServiceLoader
import kotlin.reflect.KFunction1
import kotlin.reflect.KFunction2

object HotReloadUi {
	@Volatile
	private var enabledOverride: Boolean? = null

	private val hookAvailable: Boolean by lazy {
		val ownLoader = HotReloadUi::class.java.classLoader
		val contextLoader = Thread.currentThread().contextClassLoader
		hasSourceHook(ownLoader) || (contextLoader != null && contextLoader !== ownLoader && hasSourceHook(contextLoader))
	}

	private val engine: HotReloadEngine = HotReloadEngine(
		enabledProvider = {
			enabledOverride ?: (isDevelopmentEnvironment() && hookAvailable)
		},
		mainThreadExecutor = { task ->
			val mc = Minecraft.getInstance()
			if (mc.isSameThread) {
				task.run()
			} else {
				mc.execute(task)
			}
		},
		errorFallback = { error -> HotReloadErrorOverlay(error) }
	)

	@JvmStatic
	var isEnabled: Boolean
		get() = engine.isEnabled
		set(value) {
			enabledOverride = value
		}

	@JvmStatic
	fun init() {
		if (!isDevelopmentEnvironment() && enabledOverride != true) return
		if (enabledOverride == null) {
			enabledOverride = true
		}
		val caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk { stream ->
			stream
				.dropWhile { it.className == HotReloadUi::class.java.name }
				.findFirst()
				.map { it.declaringClass }
				.orElse(null)
		}
		if (caller != null) {
			engine.registerProjectAnchor(caller)
		}
	}

	@JvmStatic
	fun init(anchorClass: Class<*>, vararg excludedClasses: Class<*>) {
		if (!isDevelopmentEnvironment() && enabledOverride != true) return
		if (enabledOverride == null) {
			enabledOverride = true
		}
		for (excluded in excludedClasses) {
			engine.excludeClass(excluded)
		}
		engine.registerProjectAnchor(anchorClass)
	}

	@JvmStatic
	fun autoContent(content: UiScope.() -> Unit): UiScope.() -> Unit =
		engine.autoContent(content)

	@JvmStatic
	fun <T> autoContainerContent(content: UiScope.(T) -> Unit): UiScope.(T) -> Unit =
		engine.autoContainerContent(content)

	@JvmStatic
	fun addWatchDirectory(path: Path) {
		engine.addWatchDirectory(path)
	}

	@JvmStatic
	fun addSourceDirectory(path: Path) {
		engine.addSourceDirectory(path)
	}

	@JvmStatic
	fun addReloadablePackage(packageName: String) {
		engine.addReloadablePackage(packageName)
	}

	@JvmStatic
	fun excludeClass(clazz: Class<*>) {
		engine.excludeClass(clazz)
	}

	@JvmStatic
	fun excludeClass(className: String) {
		engine.excludeClass(className)
	}

	@JvmStatic
	fun excludePackage(packageName: String) {
		engine.excludePackage(packageName)
	}

	@JvmStatic
	fun reloadNow() {
		engine.reloadNow()
	}

	@JvmStatic
	fun shutdown() {
		engine.shutdown()
	}

	@JvmStatic
	@JvmOverloads
	fun screen(
		title: Component,
		contentClass: Class<out HotReloadContent>,
		pauseGame: Boolean = false
	): ComposableScreen = ComposableScreen(
		title = title,
		pauseGame = pauseGame,
		content = content(contentClass)
	)

	inline fun <reified T : HotReloadContent> screen(
		title: Component,
		pauseGame: Boolean = false
	): ComposableScreen = screen(title = title, contentClass = T::class.java, pauseGame = pauseGame)

	@JvmStatic
	@JvmOverloads
	fun screen(
		title: Component,
		function: KFunction1<UiScope, Unit>,
		pauseGame: Boolean = false
	): ComposableScreen = ComposableScreen(
		title = title,
		pauseGame = pauseGame,
		content = content(function)
	)

	@JvmStatic
	@JvmOverloads
	fun screen(
		title: Component,
		ownerClassName: String,
		methodName: String,
		pauseGame: Boolean = false
	): ComposableScreen = ComposableScreen(
		title = title,
		pauseGame = pauseGame,
		content = content(ownerClassName, methodName)
	)

	@JvmStatic
	fun <T : AbstractContainerMenu> containerScreen(
		menu: T,
		inventory: Inventory,
		title: Component,
		contentClass: Class<out HotReloadContainerContent<T>>
	): ComposableContainerScreen<T> = ComposableContainerScreen(
		menu = menu,
		inventory = inventory,
		title = title,
		content = containerContent(contentClass)
	)

	inline fun <T : AbstractContainerMenu, reified C : HotReloadContainerContent<T>> containerScreen(
		menu: T,
		inventory: Inventory,
		title: Component
	): ComposableContainerScreen<T> = containerScreen(
		menu = menu,
		inventory = inventory,
		title = title,
		contentClass = C::class.java
	)

	@JvmStatic
	fun <T : AbstractContainerMenu> containerScreen(
		menu: T,
		inventory: Inventory,
		title: Component,
		function: KFunction2<UiScope, T, Unit>
	): ComposableContainerScreen<T> = ComposableContainerScreen(
		menu = menu,
		inventory = inventory,
		title = title,
		content = containerContent(function)
	)

	@JvmStatic
	fun content(contentClass: Class<out HotReloadContent>): UiScope.() -> Unit =
		engine.content(contentClass)

	inline fun <reified T : HotReloadContent> content(): UiScope.() -> Unit =
		content(T::class.java)

	@JvmStatic
	fun content(function: KFunction1<UiScope, Unit>): UiScope.() -> Unit =
		engine.content(function)

	@JvmStatic
	fun content(ownerClassName: String, methodName: String): UiScope.() -> Unit =
		engine.content(ownerClassName, methodName)

	@JvmStatic
	fun <T> containerContent(contentClass: Class<out HotReloadContainerContent<T>>): UiScope.(T) -> Unit =
		engine.containerContent(contentClass)

	@JvmStatic
	fun <T> containerContent(function: KFunction2<UiScope, T, Unit>): UiScope.(T) -> Unit =
		engine.containerContent(function)

	@JvmStatic
	@JvmOverloads
	fun registerHud(
		id: Identifier,
		contentClass: Class<out HotReloadContent>,
		anchor: HudAnchor = HudAnchor.Last
	) {
		HudOverlayRegistry.register(id = id, anchor = anchor, content = content(contentClass))
	}

	@JvmStatic
	@JvmOverloads
	fun registerHud(
		id: Identifier,
		function: KFunction1<UiScope, Unit>,
		anchor: HudAnchor = HudAnchor.Last
	) {
		HudOverlayRegistry.register(id = id, anchor = anchor, content = content(function))
	}

	private fun hasSourceHook(loader: ClassLoader): Boolean =
		runCatching {
			ServiceLoader.load(UiSourceHotReloadHook::class.java, loader).findFirst().isPresent
		}.getOrDefault(false)

	private fun isDevelopmentEnvironment(): Boolean =
		runCatching { MinecraftRuntime.isDevelopmentEnvironment }.getOrDefault(false)
}

private fun UiScope.HotReloadErrorOverlay(error: Throwable) {
	val messageLines = (error.message ?: "${error::class.simpleName}: Unknown error")
		.lines()
		.filter { it.isNotBlank() }
		.take(6)
	Box(
		modifier = Modifier.fillMaxSize().padding(12),
		contentAlignment = Alignment.Center
	) {
		Column(
			modifier = Modifier
				.background(0xDD2A1215.toInt())
				.border(1, 0xFFEF4444.toInt())
				.padding(10),
			verticalArrangement = Arrangement.spacedBy(4)
		) {
			Text("UI Hot Reload Error", color = 0xFFFCA5A5.toInt())
			for (line in messageLines) {
				Text(
					text = line,
					color = PandaTheme.Colors.TextPrimary
				)
			}
		}
	}
}
