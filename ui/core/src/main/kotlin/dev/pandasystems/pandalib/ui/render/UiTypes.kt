package dev.pandasystems.pandalib.ui.render

/** A resource name, `namespace:path`. The Minecraft platform maps it to its own resource location. */
data class UiId(val namespace: String, val path: String) {
	override fun toString() = "$namespace:$path"

	companion object {
		const val DEFAULT_NAMESPACE = "minecraft"

		/** `"minecraft:diamond"` or just `"diamond"`. */
		fun of(text: String): UiId =
			if (':' in text) UiId(text.substringBefore(':'), text.substringAfter(':')) else UiId(DEFAULT_NAMESPACE, text)
	}
}

/** The mouse cursor shapes a component can ask for. */
enum class UiCursor { PointingHand, IBeam, Crosshair, ResizeHorizontal, ResizeVertical, ResizeAll, NotAllowed }

/**
 * An item to show, without tying the UI to the game's item classes.
 *
 * The Minecraft platform draws the real item: from [handle] if it holds the game's stack, else by looking [id] up.
 * The preview draws the item's flat texture or a placeholder. [tooltip] lists the lines to show on hover.
 */
class UiItem(
	val id: UiId,
	val count: Int = 1,
	val tooltip: (() -> List<UiText>)? = null,
	val handle: Any? = null
) {
	val isEmpty: Boolean get() = count <= 0 || id.path == "air"

	companion object {
		fun of(id: String, count: Int = 1) = UiItem(UiId.of(id), count)
	}
}
