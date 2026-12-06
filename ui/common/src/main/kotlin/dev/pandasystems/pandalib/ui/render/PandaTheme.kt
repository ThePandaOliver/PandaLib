package dev.pandasystems.pandalib.ui.render

import dev.pandasystems.pandalib.core.handles.id
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.util.FormattedCharSequence

object PandaTheme {
	object Colors {
		const val Surface: Int = 0xCC1B1E26.toInt()
		const val SurfaceVariant: Int = 0xCC262B36.toInt()
		const val SurfaceBorder: Int = 0xFF444C5E.toInt()
		const val Primary: Int = 0xFF4F8FF7.toInt()
		const val PrimaryPressed: Int = 0xFF3A73D9.toInt()
		const val OnPrimary: Int = 0xFFFFFFFF.toInt()
		const val TextPrimary: Int = 0xFFFFFFFF.toInt()
		const val TextSecondary: Int = 0xFFB0B8C8.toInt()
		const val TextDisabled: Int = 0xFF707784.toInt()
		const val Divider: Int = 0x55FFFFFF
		const val InputBackground: Int = 0xFF101218.toInt()
		const val InputBorder: Int = 0xFF555D70.toInt()
		const val InputBorderFocused: Int = 0xFFFFFFFF.toInt()
		const val Selection: Int = 0x663B82F6
		const val ProgressTrack: Int = 0xFF1B1E26.toInt()
		const val ProgressFill: Int = 0xFF4ADE80.toInt()
		const val ScrollbarTrack: Int = 0x44000000
		const val ScrollbarThumb: Int = 0xAA94A3B8.toInt()
	}

	object Sprites {
		val Button = id(path = "widget/button")
		val ButtonDisabled = id(path = "widget/button_disabled")
		val ButtonHighlighted = id(path = "widget/button_highlighted")

		val Checkbox = id(path = "widget/checkbox")
		val CheckboxHighlighted = id(path = "widget/checkbox_highlighted")
		val CheckboxSelected = id(path = "widget/checkbox_selected")
		val CheckboxSelectedHighlighted = id(path = "widget/checkbox_selected_highlighted")

		val SliderTrack = id(path = "widget/slider")
		val SliderTrackHighlighted = id(path = "widget/slider_highlighted")
		val SliderHandle = id(path = "widget/slider_handle")
		val SliderHandleHighlighted = id(path = "widget/slider_handle_highlighted")

		val Slot = id(path = "container/slot")
	}
}

interface TextMeasurer {
	val lineHeight: Int
	fun width(text: String): Int
	fun width(text: Component): Int
	fun split(text: FormattedText, maxWidth: Int): List<FormattedCharSequence>
}

object MinecraftTextMeasurer : TextMeasurer {
	/** Stands in for the game's font when there is no game, i.e. in the UI preview. */
	@Volatile
	internal var replacement: TextMeasurer? = null

	private val font: Font get() = Minecraft.getInstance().font

	override val lineHeight: Int get() = replacement?.lineHeight ?: font.lineHeight

	override fun width(text: String): Int = replacement?.width(text) ?: font.width(text)

	override fun width(text: Component): Int = replacement?.width(text) ?: font.width(text)

	override fun split(text: FormattedText, maxWidth: Int): List<FormattedCharSequence> =
		replacement?.split(text, maxWidth) ?: font.split(text, maxWidth)
}
