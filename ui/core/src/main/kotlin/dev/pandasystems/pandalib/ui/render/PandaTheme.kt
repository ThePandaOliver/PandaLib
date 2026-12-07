package dev.pandasystems.pandalib.ui.render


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
		val Button = UiId.of("widget/button")
		val ButtonDisabled = UiId.of("widget/button_disabled")
		val ButtonHighlighted = UiId.of("widget/button_highlighted")

		val Checkbox = UiId.of("widget/checkbox")
		val CheckboxHighlighted = UiId.of("widget/checkbox_highlighted")
		val CheckboxSelected = UiId.of("widget/checkbox_selected")
		val CheckboxSelectedHighlighted = UiId.of("widget/checkbox_selected_highlighted")

		val SliderTrack = UiId.of("widget/slider")
		val SliderTrackHighlighted = UiId.of("widget/slider_highlighted")
		val SliderHandle = UiId.of("widget/slider_handle")
		val SliderHandleHighlighted = UiId.of("widget/slider_handle_highlighted")

		val Slot = UiId.of("container/slot")
	}
}

