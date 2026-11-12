package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.HotReloadContent
import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine
import dev.pandasystems.pandalib.ui.surface.ReloadableUiSurface
import dev.pandasystems.pandalib.ui.surface.UiReloadRegistry
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.tools.ToolProvider
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

object PersistentReloadState {
	@JvmField
	var counter: Int = 42
}

class HotReloadUiTest {

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `hot reload swaps compiled class implementation while preserving excluded state`() {
		val tempDir = Files.createTempDirectory("pandalib-hotreload-test")
		try {
			val srcDir = tempDir.resolve("src")
			val classesDir = tempDir.resolve("classes")
			Files.createDirectories(srcDir)
			Files.createDirectories(classesDir)

			compileDynamicUi(
				srcDir = srcDir,
				classesDir = classesDir,
				width = 16,
				height = 24,
				increment = 1
			)

			var activeHost: CompositionHost? = null
			lateinit var slotContent: UiScope.() -> Unit

			val engine = HotReloadEngine(
				enabledProvider = { true },
				parentClassLoader = HotReloadUiTest::class.java.classLoader,
				mainThreadExecutor = { it.run() },
				onReloadApplied = {
					activeHost?.dispose()
					activeHost = CompositionHost(content = slotContent).apply {
						layout(200, 200)
					}
				},
				debounceMs = 60_000L
			)

			try {
				engine.addWatchDirectory(classesDir)
				engine.addReloadablePackage("dev.pandasystems.hotreload.fixture")
				engine.excludeClass(PersistentReloadState::class.java)

				val initialClass = loadFixtureClass(classesDir)
				slotContent = engine.content(initialClass)

				PersistentReloadState.counter = 42
				val hostV1 = CompositionHost(content = slotContent).apply { layout(200, 200) }
				activeHost = hostV1

				val nodeV1 = hostV1.rootNode.children.single()
				assertEquals(16, nodeV1.boundsInRoot.width)
				assertEquals(24, nodeV1.boundsInRoot.height)
				assertEquals(43, PersistentReloadState.counter)

				// Recompile v2 with new dimensions and different state increment
				compileDynamicUi(
					srcDir = srcDir,
					classesDir = classesDir,
					width = 64,
					height = 48,
					increment = 10
				)

				engine.reloadNow()

				val hostV2 = requireNotNull(activeHost)
				val nodeV2 = hostV2.rootNode.children.single()
				assertEquals(64, nodeV2.boundsInRoot.width)
				assertEquals(48, nodeV2.boundsInRoot.height)
				assertEquals(53, PersistentReloadState.counter)
			} finally {
				activeHost?.dispose()
				engine.shutdown()
			}
		} finally {
			tempDir.deleteRecursively()
		}
	}

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `hot reload supports static method entrypoints and UiReloadRegistry`() {
		val tempDir = Files.createTempDirectory("pandalib-hotreload-static")
		try {
			val srcDir = tempDir.resolve("src")
			val classesDir = tempDir.resolve("classes")
			Files.createDirectories(srcDir)
			Files.createDirectories(classesDir)

			compileStaticUi(srcDir = srcDir, classesDir = classesDir, width = 22, height = 14)

			val engine = HotReloadEngine(
				enabledProvider = { true },
				parentClassLoader = HotReloadUiTest::class.java.classLoader,
				mainThreadExecutor = { it.run() },
				debounceMs = 50L
			)

			var host: CompositionHost? = null
			try {
				engine.addWatchDirectory(classesDir)
				val slotContent = engine.content("dev.pandasystems.hotreload.fixture.StaticUi", "render")

				val fakeSurface = object : ReloadableUiSurface {
					override fun reloadComposition() {
						host?.dispose()
						host = CompositionHost(content = slotContent).apply { layout(200, 200) }
					}
				}
				UiReloadRegistry.register(fakeSurface)

				host = CompositionHost(content = slotContent).apply { layout(200, 200) }
				assertEquals(22, requireNotNull(host).rootNode.children.single().boundsInRoot.width)

				compileStaticUi(srcDir = srcDir, classesDir = classesDir, width = 77, height = 33)
				engine.reloadNow()

				val reloadedNode = requireNotNull(host).rootNode.children.single()
				assertEquals(77, reloadedNode.boundsInRoot.width)
				assertEquals(33, reloadedNode.boundsInRoot.height)
			} finally {
				host?.dispose()
				engine.shutdown()
			}
		} finally {
			tempDir.deleteRecursively()
		}
	}

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `file watcher automatically triggers reload when class file changes`() {
		val tempDir = Files.createTempDirectory("pandalib-hotreload-watch")
		try {
			val srcDir = tempDir.resolve("src")
			val classesDir = tempDir.resolve("classes")
			Files.createDirectories(srcDir)
			Files.createDirectories(classesDir)

			compileDynamicUi(
				srcDir = srcDir,
				classesDir = classesDir,
				width = 12,
				height = 12,
				increment = 0
			)

			val reloadedLatch = CountDownLatch(1)
			var activeHost: CompositionHost? = null
			lateinit var slotContent: UiScope.() -> Unit

			val engine = HotReloadEngine(
				enabledProvider = { true },
				parentClassLoader = HotReloadUiTest::class.java.classLoader,
				mainThreadExecutor = { it.run() },
				onReloadApplied = {
					activeHost?.dispose()
					activeHost = CompositionHost(content = slotContent).apply {
						layout(200, 200)
					}
					reloadedLatch.countDown()
				},
				debounceMs = 80L
			)

			try {
				engine.addWatchDirectory(classesDir)
				engine.addReloadablePackage("dev.pandasystems.hotreload.fixture")
				engine.excludeClass(PersistentReloadState::class.java)

				val initialClass = loadFixtureClass(classesDir)
				slotContent = engine.content(initialClass)

				val hostV1 = CompositionHost(content = slotContent).apply { layout(200, 200) }
				activeHost = hostV1
				assertEquals(12, hostV1.rootNode.children.single().boundsInRoot.width)

				compileDynamicUi(
					srcDir = srcDir,
					classesDir = classesDir,
					width = 88,
					height = 36,
					increment = 0
				)

				assertTrue(reloadedLatch.await(5, TimeUnit.SECONDS), "Expected WatchService to trigger UI reload")
				val nodeV2 = requireNotNull(activeHost).rootNode.children.single()
				assertEquals(88, nodeV2.boundsInRoot.width)
				assertEquals(36, nodeV2.boundsInRoot.height)
			} finally {
				activeHost?.dispose()
				engine.shutdown()
			}
		} finally {
			tempDir.deleteRecursively()
		}
	}

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `autoContent reloads plain java lambda and container lambda without HotReloadContent`() {
		val tempDir = Files.createTempDirectory("pandalib-hotreload-auto")
		try {
			val srcDir = tempDir.resolve("src")
			val classesDir = tempDir.resolve("classes")
			Files.createDirectories(srcDir)
			Files.createDirectories(classesDir)

			compileAutoJavaScreen(srcDir = srcDir, classesDir = classesDir, width = 20, height = 30)

			val loader = java.net.URLClassLoader(
				arrayOf(classesDir.toUri().toURL()),
				HotReloadUiTest::class.java.classLoader
			)
			val engine = HotReloadEngine(
				enabledProvider = { true },
				parentClassLoader = loader,
				mainThreadExecutor = { it.run() },
				debounceMs = 50L
			)

			var host: CompositionHost? = null
			var containerHost: CompositionHost? = null
			try {
				val javaScreenClass = loader.loadClass("dev.pandasystems.hotreload.fixture.PlainJavaUi")
				@Suppress("UNCHECKED_CAST")
				val content = javaScreenClass
					.getMethod("createContent", HotReloadEngine::class.java, Int::class.javaPrimitiveType)
					.invoke(null, engine, 4) as UiScope.() -> Unit
				@Suppress("UNCHECKED_CAST")
				val containerContent = javaScreenClass
					.getMethod("createContainerContent", HotReloadEngine::class.java)
					.invoke(null, engine) as UiScope.(String) -> Unit

				val screenSurface = object : ReloadableUiSurface {
					override fun reloadComposition() {
						host?.dispose()
						host = UiReloadRegistry.withComposingSurface(this) {
							CompositionHost(content = content).apply { layout(200, 200) }
						}
					}
				}
				val containerSurface = object : ReloadableUiSurface {
					override fun reloadComposition() {
						containerHost?.dispose()
						containerHost = UiReloadRegistry.withComposingSurface(this) {
							CompositionHost(content = { containerContent("abc") }).apply { layout(200, 200) }
						}
					}
				}
				UiReloadRegistry.register(screenSurface)
				UiReloadRegistry.register(containerSurface)

				host = UiReloadRegistry.withComposingSurface(screenSurface) {
					CompositionHost(content = content).apply { layout(200, 200) }
				}
				containerHost = UiReloadRegistry.withComposingSurface(containerSurface) {
					CompositionHost(content = { containerContent("abc") }).apply { layout(200, 200) }
				}

				assertEquals(24, requireNotNull(host).rootNode.children.single().boundsInRoot.width)
				assertEquals(30, requireNotNull(host).rootNode.children.single().boundsInRoot.height)
				assertEquals(23, requireNotNull(containerHost).rootNode.children.single().boundsInRoot.width)

				compileAutoJavaScreen(srcDir = srcDir, classesDir = classesDir, width = 90, height = 50)
				engine.reloadNow()

				assertEquals(94, requireNotNull(host).rootNode.children.single().boundsInRoot.width)
				assertEquals(50, requireNotNull(host).rootNode.children.single().boundsInRoot.height)
				assertEquals(93, requireNotNull(containerHost).rootNode.children.single().boundsInRoot.width)
			} finally {
				host?.dispose()
				containerHost?.dispose()
				engine.shutdown()
				runCatching { loader.close() }
			}
		} finally {
			tempDir.deleteRecursively()
		}
	}

	@Suppress("UNCHECKED_CAST")
	private fun loadFixtureClass(classesDir: Path): Class<out HotReloadContent> {
		val loader = java.net.URLClassLoader(
			arrayOf(classesDir.toUri().toURL()),
			HotReloadUiTest::class.java.classLoader
		)
		return loader.loadClass("dev.pandasystems.hotreload.fixture.DynamicUi") as Class<out HotReloadContent>
	}

	private fun compileDynamicUi(
		srcDir: Path,
		classesDir: Path,
		width: Int,
		height: Int,
		increment: Int
	) {
		compileFixture(
			srcDir = srcDir,
			classesDir = classesDir,
			fileName = "DynamicUi.java",
			source = """
				package dev.pandasystems.hotreload.fixture;

				import dev.pandasystems.pandalib.ui.PersistentReloadState;
				import dev.pandasystems.pandalib.ui.components.layout.SpacerKt;
				import dev.pandasystems.pandalib.ui.dsl.UiScope;
				import dev.pandasystems.pandalib.ui.hotreload.HotReloadContent;
				import dev.pandasystems.pandalib.ui.modifier.LayoutModifiersKt;
				import dev.pandasystems.pandalib.ui.modifier.Modifier;

				public class DynamicUi implements HotReloadContent {
					@Override
					public void render(UiScope scope) {
						PersistentReloadState.counter += $increment;
						SpacerKt.Spacer(scope, LayoutModifiersKt.size(Modifier.Companion, $width, $height));
					}
				}
			""".trimIndent()
		)
	}

	private fun compileStaticUi(
		srcDir: Path,
		classesDir: Path,
		width: Int,
		height: Int
	) {
		compileFixture(
			srcDir = srcDir,
			classesDir = classesDir,
			fileName = "StaticUi.java",
			source = """
				package dev.pandasystems.hotreload.fixture;

				import dev.pandasystems.pandalib.ui.components.layout.SpacerKt;
				import dev.pandasystems.pandalib.ui.dsl.UiScope;
				import dev.pandasystems.pandalib.ui.modifier.LayoutModifiersKt;
				import dev.pandasystems.pandalib.ui.modifier.Modifier;

				public class StaticUi {
					public static void render(UiScope scope) {
						SpacerKt.Spacer(scope, LayoutModifiersKt.size(Modifier.Companion, $width, $height));
					}
				}
			""".trimIndent()
		)
	}

	private fun compileAutoJavaScreen(
		srcDir: Path,
		classesDir: Path,
		width: Int,
		height: Int
	) {
		compileFixture(
			srcDir = srcDir,
			classesDir = classesDir,
			fileName = "PlainJavaUi.java",
			source = """
				package dev.pandasystems.hotreload.fixture;

				import dev.pandasystems.pandalib.ui.components.layout.SpacerKt;
				import dev.pandasystems.pandalib.ui.dsl.UiScope;
				import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine;
				import dev.pandasystems.pandalib.ui.modifier.LayoutModifiersKt;
				import dev.pandasystems.pandalib.ui.modifier.Modifier;
				import kotlin.Unit;
				import kotlin.jvm.functions.Function1;
				import kotlin.jvm.functions.Function2;

				public class PlainJavaUi {
					public static Function1<UiScope, Unit> createContent(HotReloadEngine engine, int extra) {
						return engine.autoContent(scope -> {
							SpacerKt.Spacer(scope, LayoutModifiersKt.size(Modifier.Companion, $width + extra, $height));
							return Unit.INSTANCE;
						});
					}

					public static Function2<UiScope, String, Unit> createContainerContent(HotReloadEngine engine) {
						return engine.autoContainerContent((scope, text) -> {
							SpacerKt.Spacer(scope, LayoutModifiersKt.size(Modifier.Companion, $width + text.length(), $height));
							return Unit.INSTANCE;
						});
					}
				}
			""".trimIndent()
		)
	}

	private fun compileFixture(
		srcDir: Path,
		classesDir: Path,
		fileName: String,
		source: String
	) {
		val pkgDir = srcDir.resolve("dev/pandasystems/hotreload/fixture")
		Files.createDirectories(pkgDir)
		val javaFile = pkgDir.resolve(fileName)
		Files.writeString(javaFile, source)

		val compiler = ToolProvider.getSystemJavaCompiler()
			?: error("System Java compiler is required for HotReloadUiTest")
		val classpath = System.getProperty("java.class.path")
		val args = listOf(
			"-classpath",
			classpath,
			"-d",
			classesDir.toAbsolutePath().toString(),
			javaFile.toAbsolutePath().toString()
		)
		val exitCode = compiler.run(null, System.out, System.err, *args.toTypedArray())
		assertEquals(0, exitCode, "$fileName compilation failed")
	}
}
