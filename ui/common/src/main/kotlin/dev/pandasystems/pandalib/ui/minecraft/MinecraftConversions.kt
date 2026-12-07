package dev.pandasystems.pandalib.ui.minecraft

import com.mojang.blaze3d.platform.cursor.CursorType
import com.mojang.blaze3d.platform.cursor.CursorTypes
import dev.pandasystems.pandalib.core.handles.id
import dev.pandasystems.pandalib.ui.render.StyledChar
import dev.pandasystems.pandalib.ui.render.TextStyle
import dev.pandasystems.pandalib.ui.render.UiCursor
import dev.pandasystems.pandalib.ui.render.UiId
import dev.pandasystems.pandalib.ui.render.UiItem
import dev.pandasystems.pandalib.ui.render.UiText
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.network.chat.TextColor
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import java.util.Optional

// Conversions between the UI library's own types and the game's. The UI itself never sees the game's types.

fun Identifier.toUiId(): UiId = UiId(namespace, path)

fun UiId.toIdentifier(): Identifier = id(namespace, path)

private fun Style.toTextStyle() = TextStyle(color?.value, isBold, isItalic, isUnderlined, isStrikethrough)

private fun TextStyle.toStyle(): Style {
	var style = Style.EMPTY
	color?.let { style = style.withColor(TextColor.fromRgb(it)) }
	if (bold) style = style.withBold(true)
	if (italic) style = style.withItalic(true)
	if (underlined) style = style.withUnderlined(true)
	if (strikethrough) style = style.withStrikethrough(true)
	return style
}

/** The component's text with its colours and formatting, as the UI's text type. */
fun Component.toUiText(): UiText {
	val chars = ArrayList<StyledChar>()
	visit({ style, content ->
		val converted = style.toTextStyle()
		content.codePoints().forEach { chars.add(StyledChar(it, converted)) }
		Optional.empty<Unit>()
	}, Style.EMPTY)
	return UiText.ofChars(chars)
}

fun UiText.toFormattedCharSequence(): FormattedCharSequence {
	val styles = HashMap<TextStyle, Style>()
	return FormattedCharSequence { sink ->
		for ((index, char) in chars.withIndex()) {
			if (!sink.accept(index, styles.getOrPut(char.style) { char.style.toStyle() }, char.codePoint)) return@FormattedCharSequence false
		}
		true
	}
}

fun UiCursor.toCursorType(): CursorType = when (this) {
	UiCursor.PointingHand -> CursorTypes.POINTING_HAND
	UiCursor.IBeam -> CursorTypes.IBEAM
	UiCursor.Crosshair -> CursorTypes.CROSSHAIR
	UiCursor.ResizeHorizontal -> CursorTypes.RESIZE_EW
	UiCursor.ResizeVertical -> CursorTypes.RESIZE_NS
	UiCursor.ResizeAll -> CursorTypes.RESIZE_ALL
	UiCursor.NotAllowed -> CursorTypes.NOT_ALLOWED
}

/** An item for the UI, with the game's own tooltip. The real stack is kept, so it is drawn exactly as the game draws it. */
fun ItemStack.toUiItem(): UiItem {
	val stack = this
	return UiItem(
		id = BuiltInRegistries.ITEM.getKey(item).toUiId(),
		count = count,
		tooltip = { Screen.getTooltipFromItem(Minecraft.getInstance(), stack).map { it.toUiText() } },
		handle = stack
	)
}

/** The game's stack for [this]: the one it came from, or a new one looked up by id. */
fun UiItem.toItemStack(): ItemStack =
	(handle as? ItemStack) ?: ItemStack(BuiltInRegistries.ITEM.getValue(id.toIdentifier()), count)
