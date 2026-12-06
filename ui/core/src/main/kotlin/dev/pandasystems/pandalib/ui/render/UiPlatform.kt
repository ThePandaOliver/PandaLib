package dev.pandasystems.pandalib.ui.render

import dev.pandasystems.pandalib.ui.components.interactive.TextClipboard

/**
 * What the UI needs from the platform it runs on. The Minecraft platform and the preview each set these once at
 * start; until then the defaults let the UI run without either, which is what tests do.
 */
object UiPlatform {
	/** Set by the preview. See `isPreview` in the preview package. */
	@Volatile
	var isPreview: Boolean = false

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

	/** Plays the sound of a click on a button. Silent by default. */
	@Volatile
	var clickSound: () -> Unit = {}
}
