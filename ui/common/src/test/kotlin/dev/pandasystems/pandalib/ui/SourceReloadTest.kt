package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.RememberTransfer
import dev.pandasystems.pandalib.ui.hotreload.KotlinSourceCompiler
import dev.pandasystems.pandalib.ui.hotreload.ReloadLoader
import dev.pandasystems.pandalib.ui.hotreload.ReloadPackages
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
			val loaderOne = ReloadLoader(listOf(one), javaClass.classLoader, listOf("hotreloadfixture"))
			val greeterOne = loaderOne.loadClass("hotreloadfixture.Greeter")
			assertEquals("one", greeterOne.getMethod("hello").invoke(greeterOne.getField("INSTANCE").get(null)))

			val two = compile("two", listOf(one))
			val loaderTwo = ReloadLoader(listOf(two, one), javaClass.classLoader, listOf("hotreloadfixture"))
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
			val loaded = ReloadLoader(listOf(out), javaClass.classLoader, listOf("hotreloadfixture")).loadClass("hotreloadfixture.PayloadKt")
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
			packages = { listOf("hotreloadfixture") },
			autoReload = { true },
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
	fun `only sources and classes in the whitelisted packages are reloaded`() {
		val dir = Files.createTempDirectory("panda-reload-packages")
		val src = dir.resolve("src").createDirectories()
		val results = java.util.concurrent.LinkedBlockingQueue<Pair<ClassLoader?, Throwable?>>()
		val reloader = SourceReloader(
			roots = emptyList(),
			sourceDirs = listOf(src),
			parent = javaClass.classLoader,
			packages = { listOf("hotreloadfixture.ui") },
			autoReload = { true },
			onResult = { loader, error -> results.add(loader to error) }
		)
		try {
			// Broken on purpose: it must never reach the compiler.
			src.resolve("Outside.kt").writeText("package hotreloadfixture.uiother\nval broken: Int = \"no\"\n")
			src.resolve("Inside.kt").writeText("package hotreloadfixture.ui.widgets\nval inside = 1\n")
			val (loader, error) = assertNotNull(results.poll(60, java.util.concurrent.TimeUnit.SECONDS), "no reload result")
			assertNotNull(loader, "failed: $error")
			assertNotNull(loader.loadClass("hotreloadfixture.ui.widgets.InsideKt"))
		} finally {
			reloader.close()
			dir.toFile().deleteRecursively()
		}

		assertEquals(listOf("a.ui", "b.screens"), ReloadPackages.parse(" a.ui, b.screens.* "))
		assertEquals(listOf("dev.pandasystems.pandalib.ui"), ReloadPackages.defaultFor(listOf(javaClass)))
		assertTrue(ReloadPackages.includesClass(listOf("a.ui"), "a.ui.ScreenKt"))
		assertFalse(ReloadPackages.includesClass(listOf("a.ui"), "a.uix.ScreenKt"))
	}

	@Test
	fun `classes outside the roots and system classes come from the parent`() {
		val loader = ReloadLoader(emptyList(), javaClass.classLoader, listOf("hotreloadfixture"))
		assertSame(String::class.java, loader.loadClass("java.lang.String"))
		assertSame(UiScope::class.java, loader.loadClass(UiScope::class.java.name))
	}
}
