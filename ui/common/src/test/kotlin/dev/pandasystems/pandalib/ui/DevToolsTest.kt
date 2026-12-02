package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.components.interactive.Button
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dev.IdeBridge
import dev.pandasystems.pandalib.ui.dev.SourceTrace
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.hotreload.ClassRoots
import dev.pandasystems.pandalib.ui.hotreload.SourceWatcher
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.size
import dev.pandasystems.pandalib.ui.node.UiNode
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DevToolsTest {
	@Test
	fun `editor commands use the template if set and IntelliJ otherwise`() {
		val file = "C:/My Project/A.kt"
		assertEquals(listOf("idea64.exe", "--line", "7", file), IdeBridge.editorCommand(null, "idea64.exe", file, 7))
		assertEquals(
			listOf("C:/Program Files/code.cmd", "-g", "$file:7"),
			IdeBridge.editorCommand("\"C:/Program Files/code.cmd\" -g {file}:{line}", "idea64.exe", file, 7)
		)
		assertNull(IdeBridge.editorCommand(" ", null, file, 7))
	}

	@Test
	fun `a component redrawing itself keeps pointing at the code that used it`() {
		SourceTrace.capturing = true
		try {
			val host = CompositionHost { Button(onClick = {}) { Box(Modifier.size(40, 10)) {} } }
			host.layout(200, 100)
			fun nodes(node: UiNode): List<UiNode> = node.children.flatMap { listOf(it) + nodes(it) }
			fun files() = nodes(host.rootNode).map { it.debugSource?.primary?.file }
			val before = files()
			assertTrue(before.isNotEmpty() && before.all { it == "DevToolsTest.kt" }, "before: $before")

			// Hovering changes state inside Button, so only library code runs when it recomposes.
			InputDispatcher().updateHover(host.rootNode, 5.0, 5.0)
			assertTrue(host.recomposeIfNeeded(), "hover did not recompose")
			assertEquals(before, files())
			host.dispose()
		} finally {
			SourceTrace.capturing = false
		}
	}

	@Test
	fun `modFolders entries are parsed with or without a mod id`() {
		val sep = File.pathSeparator
		val parsed = ClassRoots.parseModFolders("mod%%a/b${sep}other%%c${sep}plain${sep}")
		assertEquals(listOf(Path.of("a/b"), Path.of("c"), Path.of("plain")), parsed)
	}

	@Test
	fun `source directories are inferred from a gradle class directory`() {
		val module = Files.createTempDirectory("panda-module")
		try {
			val classes = module.resolve("build/classes/kotlin/testmod").also { it.createDirectories() }
			val src = module.resolve("src/testmod/kotlin").also { it.createDirectories() }
			assertEquals(listOf(src.toAbsolutePath().normalize()), ClassRoots.inferSourceDirectories(classes))
		} finally {
			module.toFile().deleteRecursively()
		}
	}

	@Test
	fun `source watcher reports changed kotlin files and ignores other files`() {
		val dir = Files.createTempDirectory("panda-src")
		val changes = CopyOnWriteArrayList<Path>()
		val done = CountDownLatch(2)
		val watcher = SourceWatcher(listOf(dir), debounceMs = 50) { files ->
			files.forEach { changes.add(it.fileName); done.countDown() }
		}
		try {
			dir.resolve("Foo.kt").writeText("class Foo")
			dir.resolve("Bar.kt").writeText("class Bar")
			dir.resolve("ignored.txt").writeText("x")
			assertTrue(done.await(10, TimeUnit.SECONDS), "changes: $changes")
			assertEquals(setOf("Foo.kt", "Bar.kt"), changes.map { it.toString() }.toSet())
		} finally {
			watcher.close()
			dir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `source locations are only captured while enabled and point at the calling file`() {
		var captured: Any? = null
		val host = CompositionHost { Column { } }
		assertNull(host.rootNode.children.single().debugSource)

		SourceTrace.capturing = true
		try {
			val tracked = CompositionHost { Column { } }
			captured = tracked.rootNode.children.single().debugSource
			tracked.dispose()
		} finally {
			SourceTrace.capturing = false
		}

		val frame = assertNotNull(captured as? SourceTrace).primary
		assertEquals("DevToolsTest.kt", frame?.file)
		host.dispose()
	}
}
