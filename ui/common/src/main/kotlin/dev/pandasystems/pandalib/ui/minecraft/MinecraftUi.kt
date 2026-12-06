package dev.pandasystems.pandalib.ui.minecraft

import dev.pandasystems.pandalib.ui.components.interactive.TextClipboard
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import dev.pandasystems.pandalib.ui.render.UiPlatform
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents

/** The game's font, for laying out text. */
object MinecraftTextMeasurer : TextMeasurer {
	private val font get() = Minecraft.getInstance().font

	override val lineHeight: Int get() = font.lineHeight

	override fun width(text: String, bold: Boolean): Int =
		if (bold) font.width(Component.literal(text).withStyle(ChatFormatting.BOLD)) else font.width(text)
}

object MinecraftClipboard : TextClipboard {
	override fun getText(): String = runCatching { Minecraft.getInstance().keyboardHandler.clipboard }.getOrDefault("")

	override fun setText(text: String) {
		runCatching { Minecraft.getInstance().keyboardHandler.clipboard = text }
	}
}

/** Connects the UI library to the game. Every screen and HUD host calls [install], which only does its work once. */
object MinecraftUi {
	private var installed = false

	@Synchronized
	fun install() {
		if (installed) return
		installed = true
		UiPlatform.textMeasurer = MinecraftTextMeasurer
		UiPlatform.clipboard = MinecraftClipboard
		UiPlatform.clickSound = {
			runCatching { Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f)) }
		}
	}
}
