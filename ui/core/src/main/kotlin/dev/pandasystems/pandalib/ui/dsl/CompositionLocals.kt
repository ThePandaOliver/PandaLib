package dev.pandasystems.pandalib.ui.dsl

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.pandasystems.pandalib.ui.components.interactive.TextClipboard
import dev.pandasystems.pandalib.ui.render.ItemRenderer
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import dev.pandasystems.pandalib.ui.render.Textures
import dev.pandasystems.pandalib.ui.render.Translator
import dev.pandasystems.pandalib.ui.render.UiPlatform

/** Registry of back/close handlers, provided by every [CompositionHost]. */
val LocalNavigationRegistry: ProvidableCompositionLocal<NavigationHandlerRegistry> = staticCompositionLocalOf {
	error("No NavigationHandlerRegistry provided")
}

// Services of the platform. Unless provided, each reads what the platform installed in [UiPlatform].

val LocalTextMeasurer: ProvidableCompositionLocal<TextMeasurer> =
	compositionLocalWithComputedDefaultOf { UiPlatform.textMeasurer }

val LocalTextClipboard: ProvidableCompositionLocal<TextClipboard> =
	compositionLocalWithComputedDefaultOf { UiPlatform.clipboard }

val LocalTranslator: ProvidableCompositionLocal<Translator> =
	compositionLocalWithComputedDefaultOf { UiPlatform.translator }

val LocalTextures: ProvidableCompositionLocal<Textures> =
	compositionLocalWithComputedDefaultOf { UiPlatform.textures }

val LocalItemRenderer: ProvidableCompositionLocal<ItemRenderer> =
	compositionLocalWithComputedDefaultOf { UiPlatform.itemRenderer }
