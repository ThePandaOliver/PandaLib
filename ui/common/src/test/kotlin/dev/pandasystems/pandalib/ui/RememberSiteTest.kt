package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.isSameSite
import dev.pandasystems.pandalib.ui.hotreload.KotlinSourceCompiler
import dev.pandasystems.pandalib.ui.hotreload.ReloadLoader
import dev.pandasystems.pandalib.ui.state.MutableState
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.surface.ManagedComposition
import kotlinx.coroutines.Dispatchers
import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RememberSiteTest {
	@Test
	fun `a value is not handed to a different remember call when slots shift`() {
		var inserted = false
		var added: StringBuilder? = null
		var state: MutableState<Int>? = null
		val content: dev.pandasystems.pandalib.ui.dsl.UiScope.() -> Unit = {
			if (inserted) added = remember { StringBuilder("new") }
			state = remember { mutableStateOf(1) }
		}
		val first = CompositionHost(content = content)
		val snapshot = first.captureRememberedState { true }
		first.dispose()

		inserted = true
		val second = CompositionHost(restoredState = snapshot, content = content)

		assertEquals("new", added.toString())
		assertEquals(1, state?.value)
		second.dispose()
	}

	@Test
	fun `a reload that cannot reuse the carried over values starts clean`() {
		var needsFreshState = false
		var value: Any? = null
		val composition = ManagedComposition(Dispatchers.Unconfined, guarded = true) {
			var created = false
			value = remember { created = true; Any() }
			if (needsFreshState && !created) error("stale value")
		}
		composition.ensure()
		val first = value

		needsFreshState = true
		composition.restart(keepState = true)

		kotlin.test.assertNotSame(first, value)
		composition.dispose()
	}

	@Test
	fun `a recompiled calculation matches only while its result type is unchanged`() {
		val dir = Files.createTempDirectory("panda-remember-site")
		try {
			val source = dir.resolve("Site.kt")
			fun load(version: String, type: String, value: String): Class<*> {
				source.writeText("package hotreloadfixture\nfun site(): () -> Any { val calculation = { -> $value as $type }; return calculation }\n")
				val out = dir.resolve(version).createDirectories()
				KotlinSourceCompiler.compile(listOf(source), out, emptyList(), emptyList())
				val loader = ReloadLoader(listOf(out), javaClass.classLoader) { it.startsWith("hotreloadfixture") }
				val factory = loader.loadClass("hotreloadfixture.SiteKt").getMethod("site").invoke(null) as Any
				return factory.javaClass
			}

			val one = load("one", "Int", "1")
			assertTrue(isSameSite(one, load("two", "Int", "2")))
			assertFalse(isSameSite(one, load("three", "String", "\"text\"")))
		} finally {
			dir.toFile().deleteRecursively()
		}
	}
}
