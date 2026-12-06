package dev.pandasystems.pandalib.ui.preview

/**
 * Marks a UI function that the preview window can show without starting the game:
 *
 * ```kotlin
 * @UiPreview("Config screen", width = 480, height = 270)
 * fun UiScope.ConfigScreenPreview() { ConfigScreenContent(sampleConfig) }
 * ```
 *
 * The function must be a top level extension function on `UiScope` without other parameters, inside a hot reload
 * package. Run it with the `uiPreview` Gradle task; see the README.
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
