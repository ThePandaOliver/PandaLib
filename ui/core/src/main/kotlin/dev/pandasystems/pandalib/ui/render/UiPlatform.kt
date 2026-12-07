package dev.pandasystems.pandalib.ui.render

import dev.pandasystems.pandalib.ui.components.interactive.TextClipboard

/**
 * What the UI needs from the platform it runs on. The Minecraft platform sets these once at
 * start; until then the defaults let the UI run without the game, which is what tests do.
 */
object UiPlatform {
	@Volatile
	var textMeasurer: TextMeasurer = MonospaceTextMeasurer()

	@Volatile
	var clipboard: TextClipboard = object : TextClipboard {
		private var text = ""
		override fun getText() = text
		override fun setText(text: String) {
			this.text = text
		}
	}

	@Volatile
	var translator: Translator = Translator { key, _ -> key }

	@Volatile
	var textures: Textures = Textures { false }

	@Volatile
	var itemRenderer: ItemRenderer = ItemRenderer

	/** Plays the sound of a click on a button. Silent by default. */
	@Volatile
	var clickSound: () -> Unit = {}
}
