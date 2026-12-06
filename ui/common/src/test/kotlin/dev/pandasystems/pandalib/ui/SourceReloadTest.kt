package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.RememberTransfer
import dev.pandasystems.pandalib.ui.hotreload.KotlinSourceCompiler
import dev.pandasystems.pandalib.ui.hotreload.ReloadLoader
import dev.pandasystems.pandalib.ui.hotreload.UiAnalysis
import dev.pandasystems.pandalib.ui.hotreload.UiPurity
import dev.pandasystems.pandalib.ui.hotreload.SourceReloader
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal fun UiScope.referencedContent() {}

class SourceReloadTest {
	@Test
	fun `function references expose the owner class and name hot reload needs`() {
		val ref = (UiScope::referencedContent as Any) as CallableReference
		assertEquals("referencedContent", ref.name)
		assertEquals(Class.forName("dev.pandasystems.pandalib.ui.SourceReloadTestKt"), (ref.owner as ClassBasedDeclarationContainer).jClass)
	}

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
			analyze = { UiAnalysis(emptySet(), setOf("hotreloadfixture.EditedKt"), emptyMap(), emptyList()) },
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
	fun `a preview is reloaded together with the project classes it reaches, and only those`() {
		val dir = Files.createTempDirectory("panda-purity-reach")
		try {
			dir.resolve("Ui.kt").writeText(
				"""
				package fx
				import dev.pandasystems.pandalib.ui.dsl.UiScope
				import dev.pandasystems.pandalib.ui.preview.UiPreview
				@UiPreview fun UiScope.CleanPreview() { Helper.title() }
				object Helper { fun title() = net.minecraft.network.chat.Component.literal(Chain.name()) }
				object Chain { fun name() = "chain" }
				object Unrelated { fun x() = net.minecraft.client.Minecraft.getInstance() }
				""".trimIndent()
			)
			val out = dir.resolve("out").createDirectories()
			KotlinSourceCompiler.compile(listOf(dir.resolve("Ui.kt")), out, emptyList(), emptyList())

			val analysis = UiPurity.analyze(listOf(out))
			assertEquals(setOf("fx.UiKt"), analysis.previewClasses)
			assertTrue(analysis.violations.isEmpty(), analysis.violations.toString())
			// Unrelated uses the game but nothing in the preview reaches it, so it is not in the way.
			assertEquals(setOf("fx.UiKt", "fx.Helper", "fx.Chain"), analysis.reloaded)
		} finally {
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `a preview that reaches game code is rejected with the chain that gets there`() {
		val dir = Files.createTempDirectory("panda-purity-game")
		try {
			dir.resolve("Ui.kt").writeText(
				"""
				package fx
				import dev.pandasystems.pandalib.ui.dsl.UiScope
				import dev.pandasystems.pandalib.ui.preview.UiPreview
				@UiPreview fun UiScope.DirtyPreview() { Model.name() }
				object Model { fun name() = Game.player() }
				object Game { fun player() = net.minecraft.client.Minecraft.getInstance().toString() }
				""".trimIndent()
			)
			dir.resolve("Items.kt").writeText(
				"""
				package fx
				import dev.pandasystems.pandalib.ui.dsl.UiScope
				import dev.pandasystems.pandalib.ui.preview.UiPreview
				@UiPreview fun UiScope.ItemsPreview() { net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND) }
				""".trimIndent()
			)
			val out = dir.resolve("out").createDirectories()
			KotlinSourceCompiler.compile(listOf(dir.resolve("Ui.kt"), dir.resolve("Items.kt")), out, emptyList(), emptyList())

			val analysis = UiPurity.analyze(listOf(out))
			val message = analysis.violations["fx.UiKt"].orEmpty()
			assertTrue("UiKt" in message && "Model" in message && "Game" in message && "net.minecraft.client.Minecraft" in message, message)
			// Items and item stacks are fine to show; only the real game classes are not.
			assertTrue("fx.ItemsKt" !in analysis.violations, analysis.violations.toString())

			assertFalse(UiPurity.isForbidden("net.minecraft.network.chat.Component"))
			assertTrue(UiPurity.isForbidden("net.minecraft.client.Minecraft"))
			assertTrue(UiPurity.isForbidden("net.neoforged.fml.ModList"))
			assertFalse(UiPurity.isForbidden("java.util.List"))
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
