package dev.pandasystems.pandalib.ui.minecraft

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.pandasystems.pandalib.ui.dsl.LocalItemRenderer
import dev.pandasystems.pandalib.ui.dsl.LocalTextClipboard
import dev.pandasystems.pandalib.ui.dsl.LocalTextMeasurer
import dev.pandasystems.pandalib.ui.dsl.LocalTextures
import dev.pandasystems.pandalib.ui.dsl.LocalTranslator
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.render.ItemRenderer
import dev.pandasystems.pandalib.ui.render.Textures
import dev.pandasystems.pandalib.ui.render.Translator
import dev.pandasystems.pandalib.ui.render.UiId
import dev.pandasystems.pandalib.ui.render.UiItem
import dev.pandasystems.pandalib.ui.render.UiText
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

/** Looks text up in the game's language files. */
object MinecraftTranslator : Translator {
	override fun translate(key: String, vararg args: Any?): String =
		Component.translatable(key, *args.map { it ?: "null" }.toTypedArray()).string
}

/** The textures of the loaded resource packs. */
object MinecraftTextures : Textures {
	override fun exists(texture: UiId): Boolean =
		Minecraft.getInstance().resourceManager.getResource(texture.toIdentifier()).isPresent
}

/** Gives items the game's tooltip, also those made from an id alone. */
object MinecraftItemRenderer : ItemRenderer {
	override fun tooltip(item: UiItem): (() -> List<UiText>)? =
		item.tooltip ?: item.toItemStack().takeUnless { it.isEmpty }?.let { it.toUiItem().tooltip }
}

/** Connects the UI library to the game. */
object MinecraftUi {
	private var installed = false

	/** Sets the platform defaults, for code outside a composition. Only does its work once. */
	@Synchronized
	fun install() {
		if (installed) return
		installed = true
		UiPlatform.textMeasurer = MinecraftTextMeasurer
		UiPlatform.clipboard = MinecraftClipboard
		UiPlatform.translator = MinecraftTranslator
		UiPlatform.textures = MinecraftTextures
		UiPlatform.itemRenderer = MinecraftItemRenderer
		UiPlatform.clickSound = {
			runCatching { Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f)) }
		}
	}

	/** Wraps [content] so it composes with the game's services. Every surface does this. */
	fun content(content: @Composable UiScope.() -> Unit): @Composable UiScope.() -> Unit {
		install()
		return {
			val scope = this
			CompositionLocalProvider(
				LocalTextMeasurer provides MinecraftTextMeasurer,
				LocalTextClipboard provides MinecraftClipboard,
				LocalTranslator provides MinecraftTranslator,
				LocalTextures provides MinecraftTextures,
				LocalItemRenderer provides MinecraftItemRenderer
			) {
				scope.content()
			}
		}
	}
}
