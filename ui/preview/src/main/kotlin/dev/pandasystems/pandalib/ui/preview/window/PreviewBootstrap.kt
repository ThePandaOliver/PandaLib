package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.components.interactive.TextClipboard
import dev.pandasystems.pandalib.ui.render.UiPlatform
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection

/** Tells the UI library what the preview provides: Minecraft's font metrics and the system clipboard. */
internal object PreviewBootstrap {
	fun prepare() {
		UiPlatform.isPreview = true
		UiPlatform.textMeasurer = PreviewFont
		UiPlatform.clipboard = object : TextClipboard {
			override fun getText(): String = runCatching {
				Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as String
			}.getOrDefault("")

			override fun setText(text: String) {
				runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
			}
		}
	}
}
