package dev.pandasystems.pandalib.ui.dsl

/**
 * A value that is implicitly available to a whole subtree of the composition.
 *
 * Read it with [UiScope.current] and override it for a subtree with [UiScope.CompositionLocalProvider].
 * Values are resolved when a scope composes and are not observed, so changing a provided value
 * requires the providing scope to recompose.
 */
class CompositionLocal<T> internal constructor(defaultFactory: () -> T) {
	internal val default: T by lazy(defaultFactory)

	infix fun provides(value: T): ProvidedValue<T> = ProvidedValue(this, value)
}

class ProvidedValue<T> internal constructor(
	internal val local: CompositionLocal<T>,
	internal val value: T
)

/** Creates a [CompositionLocal]. [defaultFactory] is used when nothing was provided; it may throw. */
fun <T> compositionLocalOf(defaultFactory: () -> T): CompositionLocal<T> = CompositionLocal(defaultFactory)

/** Registry of back/close handlers, provided by every [CompositionHost]. */
val LocalNavigationRegistry: CompositionLocal<NavigationHandlerRegistry> = compositionLocalOf {
	error("No NavigationHandlerRegistry provided")
}
