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
 * The game is not running in the preview. Game code that needs no running game, such as `Mth`, works; code that needs
 * one fails with an explanation. Use `isPreview` to leave such parts out, and put game access behind a view model that
 * the UI only knows as an interface, with a mock one passed here.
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
