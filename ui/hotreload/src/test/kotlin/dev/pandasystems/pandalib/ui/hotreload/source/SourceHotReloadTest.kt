package dev.pandasystems.pandalib.ui.hotreload.source

import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.HotReloadContent
import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine
import dev.pandasystems.pandalib.ui.surface.ReloadableUiSurface
import dev.pandasystems.pandalib.ui.surface.UiReloadRegistry
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceHotReloadTest {

	@Test
	fun `inferSourceDirectories maps Gradle and IntelliJ output folders to source directories`() {
		val tempDir = Files.createTempDirectory("pandalib-infer-src")
		try {
			val gradleClasses = tempDir.resolve("build/classes/kotlin/testmod")
			val gradleKtSrc = tempDir.resolve("src/testmod/kotlin")
			val gradleJavaSrc = tempDir.resolve("src/testmod/java")
			Files.createDirectories(gradleClasses)
			Files.createDirectories(gradleKtSrc)
			Files.createDirectories(gradleJavaSrc)

			val inferred = SourceHotReloadHook.inferSourceDirectories(gradleClasses)
			assertTrue(gradleKtSrc.toAbsolutePath().normalize() in inferred)
			assertTrue(gradleJavaSrc.toAbsolutePath().normalize() in inferred)
		} finally {
			@OptIn(ExperimentalPathApi::class)
			tempDir.deleteRecursively()
		}
	}

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `compiler warmUp does not pollute output directory and leaves subsequent compile clean`() {
		val tempDir = Files.createTempDirectory("pandalib-compiler-warmup")
		try {
			val srcDir = tempDir.resolve("src")
			val outputDir = tempDir.resolve("out")
			Files.createDirectories(srcDir)
			Files.createDirectories(outputDir)

			val showcaseFile = srcDir.resolve("WarmupShowcase.kt")
			writeShowcaseKt(showcaseFile, width = 42, height = 24)

			val compiler = IncrementalUiCompiler(outputClassesDir = outputDir)
			compiler.warmUp(watchClassRoots = emptyList())

			val emittedDuringWarmup = Files.walk(outputDir).use { stream ->
				stream.filter { Files.isRegularFile(it) }.count()
			}
			assertEquals(0L, emittedDuringWarmup, "warmUp should not emit files into outputClassesDir")

			val compiled = compiler.compileFiles(
				files = setOf(showcaseFile),
				watchClassRoots = emptyList(),
				excludedClasses = emptySet()
			)
			assertTrue("dev.pandasystems.hotreload.kt.ShowcaseUi" in compiled)
			assertTrue(Files.isRegularFile(outputDir.resolve("dev/pandasystems/hotreload/kt/ShowcaseUi.class")))
		} finally {
			tempDir.deleteRecursively()
		}
	}

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `saving a kotlin ui source file compiles only that file and reloads only matching surface`() {
		val moduleDir = Files.createTempDirectory("pandalib-source-hotreload")
		try {
			val srcKotlin = moduleDir.resolve("src/main/kotlin")
			val classesDir = moduleDir.resolve("build/classes/kotlin/main")
			Files.createDirectories(srcKotlin)
			Files.createDirectories(classesDir)

			val showcaseFile = srcKotlin.resolve("dev/pandasystems/hotreload/kt/ShowcaseUi.kt")
			val unrelatedFile = srcKotlin.resolve("dev/pandasystems/hotreload/other/OtherUi.kt")
			Files.createDirectories(showcaseFile.parent)
			Files.createDirectories(unrelatedFile.parent)

			writeShowcaseKt(showcaseFile, width = 18, height = 22)
			writeOtherKt(unrelatedFile, width = 30, height = 30)

			// Initial compile (simulating initial Gradle build before game launch)
			val initialCompiler = IncrementalUiCompiler(outputClassesDir = classesDir)
			initialCompiler.compileFiles(
				files = setOf(showcaseFile, unrelatedFile),
				watchClassRoots = emptyList(),
				excludedClasses = emptySet()
			)

			val parentLoader = URLClassLoader(
				arrayOf(classesDir.toUri().toURL()),
				SourceHotReloadTest::class.java.classLoader
			)

			@Suppress("UNCHECKED_CAST")
			val showcaseClass = parentLoader.loadClass("dev.pandasystems.hotreload.kt.ShowcaseUi") as Class<out HotReloadContent>

			@Suppress("UNCHECKED_CAST")
			val otherClass = parentLoader.loadClass("dev.pandasystems.hotreload.other.OtherUi") as Class<out HotReloadContent>

			val showcaseReloadLatch = AtomicReference(CountDownLatch(1))
			val otherReloadCount = AtomicInteger(0)
			val lastError = AtomicReference<Throwable?>(null)

			val engine = HotReloadEngine(
				enabledProvider = { true },
				parentClassLoader = parentLoader,
				mainThreadExecutor = { it.run() },
				debounceMs = 80L,
				errorFallback = { err -> lastError.set(err) }
			)

			var showcaseHost: CompositionHost? = null
			var otherHost: CompositionHost? = null

			try {
				lateinit var showcaseContent: UiScope.() -> Unit
				lateinit var otherContent: UiScope.() -> Unit

				val showcaseSurface = object : ReloadableUiSurface {
					override fun reloadComposition() {
						showcaseHost?.dispose()
						showcaseHost = UiReloadRegistry.withComposingSurface(this) {
							CompositionHost(content = showcaseContent).apply { layout(200, 200) }
						}
						showcaseReloadLatch.get().countDown()
					}
				}

				val otherSurface = object : ReloadableUiSurface {
					override fun reloadComposition() {
						otherReloadCount.incrementAndGet()
						otherHost?.dispose()
						otherHost = UiReloadRegistry.withComposingSurface(this) {
							CompositionHost(content = otherContent).apply { layout(200, 200) }
						}
					}
				}

				showcaseContent = engine.content(showcaseClass)
				otherContent = engine.content(otherClass)

				showcaseHost = UiReloadRegistry.withComposingSurface(showcaseSurface) {
					CompositionHost(content = showcaseContent).apply { layout(200, 200) }
				}
				otherHost = UiReloadRegistry.withComposingSurface(otherSurface) {
					CompositionHost(content = otherContent).apply { layout(200, 200) }
				}

				assertEquals(18, requireNotNull(showcaseHost).rootNode.children.single().boundsInRoot.width)
				assertEquals(22, requireNotNull(showcaseHost).rootNode.children.single().boundsInRoot.height)
				assertEquals(0, otherReloadCount.get())

				// Simulate saving ShowcaseUi.kt with updated dimensions
				writeShowcaseKt(showcaseFile, width = 92, height = 44)

				assertTrue(
					showcaseReloadLatch.get().await(20, TimeUnit.SECONDS),
					"Expected compile-on-save to reload ShowcaseUi"
				)
				assertNull(lastError.get())
				assertEquals(92, requireNotNull(showcaseHost).rootNode.children.single().boundsInRoot.width)
				assertEquals(44, requireNotNull(showcaseHost).rootNode.children.single().boundsInRoot.height)
				assertEquals(0, otherReloadCount.get(), "Unrelated surface should not be reloaded")

				// Simulate saving broken Kotlin syntax and verify error fallback triggers safely
				showcaseReloadLatch.set(CountDownLatch(1))
				Files.writeString(showcaseFile, "package dev.pandasystems.hotreload.kt\nclass Broken { fun x( }")

				// Wait briefly for compile failure to propagate
				val errorDeadline = System.currentTimeMillis() + 15_000L
				while (lastError.get() == null && System.currentTimeMillis() < errorDeadline) {
					Thread.sleep(50)
				}
				assertNotNull(lastError.get(), "Expected syntax error to surface via errorFallback")

				// Fix syntax and save again -> error clears and new dimensions render
				lastError.set(null)
				showcaseReloadLatch.set(CountDownLatch(1))
				writeShowcaseKt(showcaseFile, width = 55, height = 66)

				assertTrue(
					showcaseReloadLatch.get().await(20, TimeUnit.SECONDS),
					"Expected compile-on-save recovery after fixing syntax error"
				)
				assertNull(lastError.get())
				assertEquals(55, requireNotNull(showcaseHost).rootNode.children.single().boundsInRoot.width)
				assertEquals(66, requireNotNull(showcaseHost).rootNode.children.single().boundsInRoot.height)
			} finally {
				showcaseHost?.dispose()
				otherHost?.dispose()
				engine.shutdown()
				runCatching { parentLoader.close() }
			}
		} finally {
			moduleDir.deleteRecursively()
		}
	}

	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `plain inline kotlin lambdas in same package auto-reload only affected surface even with lambda renumbering`() {
		val moduleDir = Files.createTempDirectory("pandalib-auto-hotreload")
		try {
			val srcKotlin = moduleDir.resolve("src/main/kotlin")
			val classesDir = moduleDir.resolve("build/classes/kotlin/main")
			Files.createDirectories(srcKotlin)
			Files.createDirectories(classesDir)

			val screenOneFile = srcKotlin.resolve("dev/pandasystems/hotreload/samepkg/ScreenOne.kt")
			val screenTwoFile = srcKotlin.resolve("dev/pandasystems/hotreload/samepkg/ScreenTwo.kt")
			Files.createDirectories(screenOneFile.parent)

			Files.writeString(
				screenOneFile,
				"""
				package dev.pandasystems.hotreload.samepkg

				import dev.pandasystems.pandalib.ui.components.layout.Spacer
				import dev.pandasystems.pandalib.ui.dsl.UiScope
				import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine
				import dev.pandasystems.pandalib.ui.modifier.Modifier
				import dev.pandasystems.pandalib.ui.modifier.size

				fun createScreenOne(engine: HotReloadEngine, bonusWidth: Int): UiScope.() -> Unit {
					return engine.autoContent {
						Spacer(Modifier.size(10 + bonusWidth, 20))
					}
				}
				""".trimIndent()
			)
			Files.writeString(
				screenTwoFile,
				"""
				package dev.pandasystems.hotreload.samepkg

				import dev.pandasystems.pandalib.ui.components.layout.Spacer
				import dev.pandasystems.pandalib.ui.dsl.UiScope
				import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine
				import dev.pandasystems.pandalib.ui.modifier.Modifier
				import dev.pandasystems.pandalib.ui.modifier.size

				fun createScreenTwo(engine: HotReloadEngine): UiScope.() -> Unit {
					return engine.autoContent {
						Spacer(Modifier.size(31, 41))
					}
				}
				""".trimIndent()
			)

			val initialCompiler = IncrementalUiCompiler(outputClassesDir = classesDir)
			initialCompiler.compileFiles(
				files = setOf(screenOneFile, screenTwoFile),
				watchClassRoots = emptyList(),
				excludedClasses = emptySet()
			)

			val parentLoader = URLClassLoader(
				arrayOf(classesDir.toUri().toURL()),
				SourceHotReloadTest::class.java.classLoader
			)

			val screenOneReloadLatch = AtomicReference(CountDownLatch(1))
			val screenTwoReloadCount = AtomicInteger(0)
			val lastError = AtomicReference<Throwable?>(null)

			val engine = HotReloadEngine(
				enabledProvider = { true },
				parentClassLoader = parentLoader,
				mainThreadExecutor = { it.run() },
				debounceMs = 80L,
				errorFallback = { err -> lastError.set(err) }
			)

			var hostOne: CompositionHost? = null
			var hostTwo: CompositionHost? = null

			try {
				val screenOneKt = parentLoader.loadClass("dev.pandasystems.hotreload.samepkg.ScreenOneKt")
				val screenTwoKt = parentLoader.loadClass("dev.pandasystems.hotreload.samepkg.ScreenTwoKt")

				@Suppress("UNCHECKED_CAST")
				val contentOne = screenOneKt
					.getMethod("createScreenOne", HotReloadEngine::class.java, Int::class.javaPrimitiveType)
					.invoke(null, engine, 5) as UiScope.() -> Unit

				@Suppress("UNCHECKED_CAST")
				val contentTwo = screenTwoKt
					.getMethod("createScreenTwo", HotReloadEngine::class.java)
					.invoke(null, engine) as UiScope.() -> Unit

				val surfaceOne = object : ReloadableUiSurface {
					override fun reloadComposition() {
						hostOne?.dispose()
						hostOne = UiReloadRegistry.withComposingSurface(this) {
							CompositionHost(content = contentOne).apply { layout(200, 200) }
						}
						screenOneReloadLatch.get().countDown()
					}
				}

				val surfaceTwo = object : ReloadableUiSurface {
					override fun reloadComposition() {
						screenTwoReloadCount.incrementAndGet()
						hostTwo?.dispose()
						hostTwo = UiReloadRegistry.withComposingSurface(this) {
							CompositionHost(content = contentTwo).apply { layout(200, 200) }
						}
					}
				}

				hostOne = UiReloadRegistry.withComposingSurface(surfaceOne) {
					CompositionHost(content = contentOne).apply { layout(200, 200) }
				}
				hostTwo = UiReloadRegistry.withComposingSurface(surfaceTwo) {
					CompositionHost(content = contentTwo).apply { layout(200, 200) }
				}

				assertEquals(15, requireNotNull(hostOne).rootNode.children.single().boundsInRoot.width)
				assertEquals(20, requireNotNull(hostOne).rootNode.children.single().boundsInRoot.height)
				assertEquals(31, requireNotNull(hostTwo).rootNode.children.single().boundsInRoot.width)

				// Edit ScreenOne.kt: insert a lambda before autoContent (causes Kotlin $lambda$0 -> $lambda$1 renumbering)
				// AND add a nested lambda inside the UI block while still using the captured bonusWidth.
				Files.writeString(
					screenOneFile,
					"""
					package dev.pandasystems.hotreload.samepkg

					import dev.pandasystems.pandalib.ui.components.layout.Box
					import dev.pandasystems.pandalib.ui.components.layout.Spacer
					import dev.pandasystems.pandalib.ui.dsl.UiScope
					import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine
					import dev.pandasystems.pandalib.ui.modifier.Modifier
					import dev.pandasystems.pandalib.ui.modifier.size

					fun createScreenOne(engine: HotReloadEngine, bonusWidth: Int): UiScope.() -> Unit {
						val unrelatedLambda = { 123 }
						unrelatedLambda()
						return engine.autoContent {
							Box {
								Spacer(Modifier.size(70 + bonusWidth, 88))
							}
						}
					}
					""".trimIndent()
				)

				assertTrue(
					screenOneReloadLatch.get().await(20, TimeUnit.SECONDS),
					"Expected inline lambda compile-on-save to reload ScreenOne"
				)
				assertNull(lastError.get())
				val boxNode = requireNotNull(hostOne).rootNode.children.single()
				val spacerNode = boxNode.children.single()
				assertEquals(75, spacerNode.boundsInRoot.width)
				assertEquals(88, spacerNode.boundsInRoot.height)
				assertEquals(
					0,
					screenTwoReloadCount.get(),
					"ScreenTwo in the same package should not be reloaded when only ScreenOne changed"
				)
			} finally {
				hostOne?.dispose()
				hostTwo?.dispose()
				engine.shutdown()
				runCatching { parentLoader.close() }
			}
		} finally {
			moduleDir.deleteRecursively()
		}
	}

	private fun writeShowcaseKt(file: Path, width: Int, height: Int) {
		Files.writeString(
			file,
			"""
			package dev.pandasystems.hotreload.kt

			import dev.pandasystems.pandalib.ui.components.layout.Spacer
			import dev.pandasystems.pandalib.ui.dsl.UiScope
			import dev.pandasystems.pandalib.ui.hotreload.HotReloadContent
			import dev.pandasystems.pandalib.ui.modifier.Modifier
			import dev.pandasystems.pandalib.ui.modifier.size

			class ShowcaseUi : HotReloadContent {
				override fun UiScope.render() {
					Spacer(Modifier.size($width, $height))
				}
			}
			""".trimIndent()
		)
	}

	private fun writeOtherKt(file: Path, width: Int, height: Int) {
		Files.writeString(
			file,
			"""
			package dev.pandasystems.hotreload.other

			import dev.pandasystems.pandalib.ui.components.layout.Spacer
			import dev.pandasystems.pandalib.ui.dsl.UiScope
			import dev.pandasystems.pandalib.ui.hotreload.HotReloadContent
			import dev.pandasystems.pandalib.ui.modifier.Modifier
			import dev.pandasystems.pandalib.ui.modifier.size

			class OtherUi : HotReloadContent {
				override fun UiScope.render() {
					Spacer(Modifier.size($width, $height))
				}
			}
			""".trimIndent()
		)
	}
}
