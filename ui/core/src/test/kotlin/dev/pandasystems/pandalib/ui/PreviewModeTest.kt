package dev.pandasystems.pandalib.ui

import dev.pandasystems.pandalib.ui.dev.describe
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.preview.isPreview
import dev.pandasystems.pandalib.ui.render.UiPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PreviewModeTest {
	@Test
	fun `isPreview is false in the game and true when the preview says so`() {
		var seen: Boolean? = null
		CompositionHost { seen = isPreview }.dispose()
		assertEquals(false, seen)

		UiPlatform.isPreview = true
		try {
			CompositionHost { seen = isPreview }.dispose()
			assertEquals(true, seen)
		} finally {
			UiPlatform.isPreview = false
		}
	}

	@Test
	fun `an error that came out of game code says that no game is running`() {
		val error = IllegalStateException("not bootstrapped").apply {
			stackTrace = arrayOf(
				StackTraceElement("net.minecraft.client.Minecraft", "getInstance", "Minecraft.java", 10),
				StackTraceElement("my.mod.ui.ConfigScreenKt", "ConfigScreen", "ConfigScreen.kt", 42)
			)
		}
		val lines = describe(error)
		assertTrue(lines.any { "Minecraft.getInstance" in it && "no game is running" in it }, lines.toString())
		assertTrue(lines.any { "isPreview" in it }, lines.toString())
		assertTrue(lines.any { it.startsWith("at ConfigScreen.kt:42") || "ConfigScreen.kt:42" in it }, lines.toString())
	}

	@Test
	fun `a null game instance in a helpful null pointer message is recognised too`() {
		val error = NullPointerException(
			"Cannot invoke \"net.minecraft.client.gui.Font.width(String)\" because the return value of " +
				"\"net.minecraft.client.Minecraft.getInstance()\" is null"
		)
		assertTrue(describe(error).any { "no game is running" in it })
	}

	@Test
	fun `ordinary errors get no game hint`() {
		val lines = describe(IllegalArgumentException("bad size"))
		assertFalse(lines.any { "no game is running" in it }, lines.toString())
	}
}
