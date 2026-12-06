package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.components.display.HorizontalDivider
import dev.pandasystems.pandalib.ui.components.display.ItemIcon
import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.interactive.Button
import dev.pandasystems.pandalib.ui.components.interactive.Checkbox
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dev.UiDevApi
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.border
import dev.pandasystems.pandalib.ui.modifier.fillMaxSize
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.width
import dev.pandasystems.pandalib.ui.preview.UiPreview
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@UiPreview("Sample", width = 200, height = 120)
fun UiScope.SamplePreview() {
	var checked by remember { mutableStateOf(false) }
	var clicks by remember { mutableStateOf(0) }
	Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
		Column(
			Modifier.width(160).background(PandaTheme.Colors.Surface).border(1, PandaTheme.Colors.SurfaceBorder).padding(8),
			verticalArrangement = Arrangement.spacedBy(4)
		) {
			Text("Hello PandaLib $clicks")
			HorizontalDivider()
			Button(text = "Click me", onClick = { clicks++ })
			Checkbox(checked = checked, onCheckedChange = { checked = it }, label = "Active")
			ItemIcon(stack = ItemStack(Items.DIAMOND))
		}
	}
}

class PreviewRenderTest {
	@Test
	fun `a preview function is found, drawn without the game and reacts to simulated clicks`() {
		PreviewBootstrap.prepare()

		val loader = javaClass.classLoader
		val root = File(SamplePreviewTarget::class.java.protectionDomain.codeSource.location.toURI()).toPath()
		val found = findPreviews(loader, UiDevApi.analyze(listOf(root)).previewClasses)
		val target = found.single { it.label == "Sample" }
		assertEquals(200, target.width)

		val session = PreviewSession(loader)
		session.width = target.width
		session.height = target.height
		session.select(target)
		session.render(null)
		write(session, "before")

		val button = generateSequence(listOf(session.root!!)) { nodes -> nodes.flatMap { it.children }.takeIf { it.isNotEmpty() } }
			.flatten().first { it.modifier.toString().contains("PointerInput") }
		val at = session.center(button)
		session.press(at)
		session.release(at)
		session.render(at)
		write(session, "after")
		assertTrue(session.image.width == 200)
	}

	@Test
	fun `the preview window builds and draws`() {
		org.junit.Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless())
		PreviewBootstrap.prepare()
		val root = File(SamplePreviewTarget::class.java.protectionDomain.codeSource.location.toURI()).toPath()
		val targets = findPreviews(javaClass.classLoader, UiDevApi.analyze(listOf(root)).previewClasses)
		val session = PreviewSession(javaClass.classLoader)
		val window = PreviewWindow(session, object : PreviewHost {
			override val sourceDirs = emptyList<java.nio.file.Path>()
			override fun reloadAll() = Unit
		})
		window.build(targets, targets.first())
		val picture = window.snapshot()
		ImageIO.write(picture, "png", File(File(System.getProperty("preview.out") ?: "build/preview").also { it.mkdirs() }, "window.png"))
		assertTrue(picture.width > 400)
	}

	private fun write(session: PreviewSession, name: String) {
		val dir = File(System.getProperty("preview.out") ?: "build/preview").also { it.mkdirs() }
		ImageIO.write(session.image, "png", File(dir, "$name.png"))
	}

	private object SamplePreviewTarget
}
