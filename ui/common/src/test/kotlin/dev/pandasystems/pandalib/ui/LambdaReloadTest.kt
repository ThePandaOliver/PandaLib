package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.hotreload.KotlinSourceCompiler
import dev.pandasystems.pandalib.ui.hotreload.ReloadLoader
import dev.pandasystems.pandalib.ui.hotreload.ReloadableLambda
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LambdaReloadTest {
	@Test
	@Suppress("UNCHECKED_CAST")
	fun `a lambda is re-created from its recompiled class with the same captures`() {
		val dir = Files.createTempDirectory("panda-reload-lambda")
		try {
			val source = dir.resolve("Lambdas.kt")
			fun load(version: String, previous: List<Path>): Pair<Path, ClassLoader> {
				source.writeText(
					"package hotreloadfixture\n" +
						"fun plain(): () -> String = { \"$version\" }\n" +
						"fun capturing(first: String, number: Int, second: String): (String) -> String =\n" +
						"\t{ x -> \"$version \$first \$number \$second \$x\" }\n"
				)
				val out = dir.resolve("out-$version").createDirectories()
				KotlinSourceCompiler.compile(listOf(source), out, previous, previous)
				return out to ReloadLoader(listOf(out) + previous, javaClass.classLoader, listOf("hotreloadfixture"))
			}

			val (one, loaderOne) = load("one", emptyList())
			val factories = loaderOne.loadClass("hotreloadfixture.LambdasKt")
			val plain = factories.getMethod("plain").invoke(null) as () -> String
			val capturing = factories.methods.single { it.name == "capturing" }.invoke(null, "a", 2, "c") as (String) -> String
			assertTrue(ReloadableLambda.isSupported(plain))
			assertTrue(ReloadableLambda.isSupported(capturing))

			val (_, loaderTwo) = load("two", listOf(one))
			val newPlain = ReloadableLambda.recreate(loaderTwo.loadClass(plain.javaClass.name), plain) as () -> String
			val newCapturing = ReloadableLambda.recreate(loaderTwo.loadClass(capturing.javaClass.name), capturing) as (String) -> String
			assertEquals("two", newPlain())
			assertEquals("two a 2 c x", newCapturing("x"))
		} finally {
			dir.toFile().deleteRecursively()
		}
	}
}
