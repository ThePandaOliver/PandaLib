package dev.pandasystems.pandalib.ui.render

/** Looks up localised text. */
fun interface Translator {
	/** The text for [key] with [args] filled in, or [key] itself if there is none. */
	fun translate(key: String, vararg args: Any?): String
}

/** What textures the platform has. */
fun interface Textures {
	fun exists(texture: UiId): Boolean
}

/** How items are shown. */
interface ItemRenderer {
	/** The lines to show when hovering [item], or null for none. */
	fun tooltip(item: UiItem): (() -> List<UiText>)? = item.tooltip

	fun DrawScope.draw(item: UiItem, x: Int, y: Int, decorations: Boolean, countText: String?) {
		drawItem(item, x, y, decorations, countText)
	}

	companion object Default : ItemRenderer
}
