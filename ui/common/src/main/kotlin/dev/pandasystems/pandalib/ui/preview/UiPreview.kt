package dev.pandasystems.pandalib.ui.preview

/**
 * Marks a UI function that the preview window can show without starting the game:
 *
 * ```kotlin
 * @UiPreview("Config screen", width = 480, height = 270)
 * fun UiScope.ConfigScreenPreview() { ConfigScreenContent(MockConfigViewModel()) }
 * ```
 *
 * The function must be a top level extension function on `UiScope` without other parameters.
 *
 * The preview runs without the game, so the UI it shows must not use game code: not `Minecraft`, levels, players,
 * packets, or the mod loaders. Everything the preview reaches is checked, and if something does, the preview says
 * which class gets there instead of running. Chat components, resource ids, item stacks and the UI library itself
 * are fine. Put game access behind a view model that the UI only knows as an interface, and pass a mock one here.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class UiPreview(
	/** The name in the preview's list. The function name when empty. */
	val name: String = "",
	/** Size in GUI pixels, as the screen would see it. 0 uses the window's current size. */
	val width: Int = 0,
	val height: Int = 0
)
