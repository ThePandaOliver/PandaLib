package dev.pandasystems.pandalib.testmod.ui

import dev.pandasystems.pandalib.ui.surface.ComposableScreen
import net.minecraft.network.chat.Component

fun createUiShowcaseScreen(state: UiShowcaseState): ComposableScreen =
	ComposableScreen(title = Component.literal("PandaLib UI Showcase")) { UiShowcaseScreenContent(state) }
