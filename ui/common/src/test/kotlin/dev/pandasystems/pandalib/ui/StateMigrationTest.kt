package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.hotreloadfixture.MigrationFixture
import dev.pandasystems.pandalib.ui.hotreload.HotReloadEngine
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertEquals

class StateMigrationTest {
	@Test
	fun `reloading an object keeps its state without excluding it`() {
		MigrationFixture.counter = 7
		MigrationFixture.shared.value = 3

		val root = HotReloadEngine.resolveClassRoot(MigrationFixture::class.java)!!
		val engine = HotReloadEngine(enabledProvider = { true })
		engine.addWatchDirectory(root)
		engine.addReloadablePackage("dev.pandasystems.pandalib.hotreloadfixture")
		engine.addReloadableClass(MigrationFixture::class.java.name)

		val loader = engine.classLoaderForTest()!!
		val reloaded = loader.loadClass(MigrationFixture::class.java.name)
		assertNotSame(MigrationFixture::class.java, reloaded, "class should be reloaded in a new loader")

		val instance = reloaded.getDeclaredField("INSTANCE").get(null)
		// UI state holder is the very same object, so composition keeps observing it.
		assertSame(MigrationFixture.shared, reloaded.getDeclaredField("shared").apply { isAccessible = true }.get(instance))
		// plain var state carried over
		assertEquals(7, reloaded.getDeclaredField("counter").apply { isAccessible = true }.getInt(instance))
	}
}
