package dev.pandasystems.pandalib.testmod.ui

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.surface.ComposableScreen
import net.minecraft.network.chat.Component

/**
 * The game side of the showcase. It is kept out of UiShowcaseScreen.kt on purpose: that file is previewed without
 * the game, so it must not mention Minecraft.
 */
fun createUiShowcaseScreen(): ComposableScreen =
	ComposableScreen(title = Component.literal("PandaLib UI Showcase")) { UiShowcaseScreenContent() }
