package dev.pandasystems.pandalib.ui.preview.engine

import dev.pandasystems.pandalib.ui.dsl.UiScope
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal fun UiScope.referencedContent() {}

class SourceReloadTest {
	@Test
	fun `an edited source file compiles and loads in a fresh loader`() {
		val dir = Files.createTempDirectory("panda-reload")
		try {
			val source = dir.resolve("Greeter.kt")
			fun compile(version: String, previous: List<Path>): Path {
				source.writeText("package hotreloadfixture\nobject Greeter { fun hello() = \"$version\" }\n")
				val out = dir.resolve("out-$version").createDirectories()
				KotlinSourceCompiler.compile(listOf(source), out, previous, previous)
				return out
			}

			val one = compile("one", emptyList())
			val loaderOne = ReloadLoader(listOf(one), javaClass.classLoader) { it.startsWith("hotreloadfixture") }
			val greeterOne = loaderOne.loadClass("hotreloadfixture.Greeter")
			assertEquals("one", greeterOne.getMethod("hello").invoke(greeterOne.getField("INSTANCE").get(null)))

			val two = compile("two", listOf(one))
			val loaderTwo = ReloadLoader(listOf(two, one), javaClass.classLoader) { it.startsWith("hotreloadfixture") }
			val greeterTwo = loaderTwo.loadClass("hotreloadfixture.Greeter")
			assertEquals("two", greeterTwo.getMethod("hello").invoke(greeterTwo.getField("INSTANCE").get(null)))
			assertNotSame(greeterOne, greeterTwo)

			// Values of reloaded classes cannot be carried over; library and plain values can.
			assertFalse(RememberTransfer.isTransferable(greeterOne.getField("INSTANCE").get(null)))
			assertTrue(RememberTransfer.isTransferable("text"))
			assertTrue(RememberTransfer.isTransferable(listOf(1, 2, 3)))
			assertFalse(RememberTransfer.isTransferable(listOf(1, greeterTwo.getField("INSTANCE").get(null))))
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `serializable classes get their generated serializer`() {
		val dir = Files.createTempDirectory("panda-reload-serialization")
		try {
			val source = dir.resolve("Payload.kt")
			source.writeText(
				"package hotreloadfixture\n" +
					"@kotlinx.serialization.Serializable data class Payload(val nonce: Long)\n" +
					"fun serialName() = Payload.serializer().descriptor.serialName\n"
			)
			val out = dir.resolve("out").createDirectories()
			KotlinSourceCompiler.compile(listOf(source), out, emptyList(), emptyList())
			val loaded = ReloadLoader(listOf(out), javaClass.classLoader) { it.startsWith("hotreloadfixture") }.loadClass("hotreloadfixture.PayloadKt")
			assertEquals("hotreloadfixture.Payload", loaded.getMethod("serialName").invoke(null))
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `compile errors are reported with file and line`() {
		val dir = Files.createTempDirectory("panda-reload-error")
		try {
			val source = dir.resolve("Broken.kt").also { it.writeText("package hotreloadfixture\nval x: Int = \"no\"\n") }
			val error = runCatching {
				KotlinSourceCompiler.compile(listOf(source), dir.resolve("out").createDirectories(), emptyList(), emptyList())
			}.exceptionOrNull()
			assertTrue(error?.message?.contains("Broken.kt:2") == true, "message: ${error?.message}")
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `a reload works again after a failed compile is fixed`() {
		val dir = Files.createTempDirectory("panda-reload-recover")
		val src = dir.resolve("src").createDirectories()
		val results = java.util.concurrent.LinkedBlockingQueue<Pair<ClassLoader?, Throwable?>>()
		val reloader = SourceReloader(
			roots = emptyList(),
			sourceDirs = listOf(src),
			parent = javaClass.classLoader,
			onResult = { loader, error -> results.add(loader to error) }
		)
		try {
			fun edit(body: String) = src.resolve("Edited.kt").writeText("package hotreloadfixture\nval edited: String = $body\n")
			fun next() = assertNotNull(results.poll(60, java.util.concurrent.TimeUnit.SECONDS), "no reload result")

			edit("\"ok\"")
			assertNotNull(next().first)

			edit("1") // type mismatch: does not compile
			val failed = next()
			assertNotNull(failed.second)

			edit("\"fixed\"") // must work again, whatever the failed attempt left behind
			val recovered = next()
			assertNotNull(recovered.first, "still failing: ${recovered.second}")
			assertEquals("fixed", recovered.first!!.loadClass("hotreloadfixture.EditedKt").getMethod("getEdited").invoke(null))
		} finally {
			reloader.close()
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `previews are found by their annotation without loading any class`() {
		val dir = Files.createTempDirectory("panda-scan")
		try {
			dir.resolve("Ui.kt").writeText(
				"""
				package fx
				import dev.pandasystems.pandalib.ui.dsl.UiScope
				import dev.pandasystems.pandalib.ui.preview.UiPreview
				@UiPreview fun UiScope.OnePreview() { }
				fun UiScope.NotAPreview() { }
				object Other { fun x() = 1 }
				""".trimIndent()
			)
			val out = dir.resolve("out").createDirectories()
			KotlinSourceCompiler.compile(listOf(dir.resolve("Ui.kt")), out, emptyList(), emptyList())

			assertEquals(setOf("fx.UiKt"), PreviewScan.analyze(listOf(out)).previewClasses)
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `UI code that reaches for the game fails with a message that says what to do`() {
		val dir = Files.createTempDirectory("panda-hiding")
		try {
			dir.resolve("Game.kt").writeText(
				"""
				package fx
				object Game { fun name(): String = Class.forName("net.minecraft.client.Minecraft").name }
				object Fine { fun name() = "fine" }
				""".trimIndent()
			)
			val out = dir.resolve("out").createDirectories()
			KotlinSourceCompiler.compile(listOf(dir.resolve("Game.kt")), out, emptyList(), emptyList())

			val hidden = GameHidingLoader(javaClass.classLoader)
			val loader = ReloadLoader(listOf(out), hidden) { true }
			assertEquals("fine", loader.loadClass("fx.Fine").getMethod("name").invoke(loader.loadClass("fx.Fine").getField("INSTANCE").get(null)))

			val failure = assertFailsWith<ClassNotFoundException> { hidden.loadClass("net.minecraft.client.Minecraft") }
			assertTrue("view model" in failure.message.orEmpty(), failure.message)
			assertFailsWith<ClassNotFoundException> { loader.loadClass("net.neoforged.fml.ModList") }
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `game side files in the same folder still compile, they just cannot be run from the UI`() {
		val dir = Files.createTempDirectory("panda-gameside")
		try {
			dir.resolve("GameSide.kt").writeText(
				"""
				package fx
				object GameSide { fun title() = net.minecraft.network.chat.Component.literal("game") }
				""".trimIndent()
			)
			val out = dir.resolve("out").createDirectories()
			KotlinSourceCompiler.compile(listOf(dir.resolve("GameSide.kt")), out, emptyList(), emptyList())

			val loader = ReloadLoader(listOf(out), GameHidingLoader(javaClass.classLoader)) { true }
			val gameSide = loader.loadClass("fx.GameSide")
			val failure = runCatching { gameSide.getMethod("title").invoke(gameSide.getField("INSTANCE").get(null)) }.exceptionOrNull()
			assertTrue(generateSequence(failure) { it.cause }.any { it is ClassNotFoundException || it is NoClassDefFoundError }, failure.toString())
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `classes outside the roots and system classes come from the parent`() {
		val loader = ReloadLoader(emptyList(), javaClass.classLoader) { it.startsWith("hotreloadfixture") }
		assertSame(String::class.java, loader.loadClass("java.lang.String"))
		assertSame(UiScope::class.java, loader.loadClass(UiScope::class.java.name))
	}
}
