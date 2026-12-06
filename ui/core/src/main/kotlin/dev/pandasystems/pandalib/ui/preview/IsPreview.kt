package dev.pandasystems.pandalib.ui.preview

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.render.UiPlatform

/**
 * True while the UI is shown by the preview rather than in the game. Use it to leave out what cannot work without a
 * running game, such as an entity or world view, and draw a placeholder instead:
 *
 * ```kotlin
 * if (isPreview) Box(Modifier.size(64, 64).background(0xFF444444.toInt())) {} else EntityView(entity)
 * ```
 */
val UiScope.isPreview: Boolean get() = UiPlatform.isPreview
