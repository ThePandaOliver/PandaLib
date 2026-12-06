package dev.pandasystems.pandalib.ui.hotreload

import java.lang.reflect.Modifier

/**
 * A lambda that was compiled to a class of its own (`-Xlambdas=class`), so a newer version of it can be found by
 * name and re-created with the values the original captured.
 *
 * Without that compiler argument a lambda is an anonymous runtime class with nothing to look it up by.
 */
internal object ReloadableLambda {
	fun isSupported(function: Any): Boolean = function.javaClass.superclass == kotlin.jvm.internal.Lambda::class.java

	/** An instance of [type], a recompile of [original]'s class, holding the same captured values. */
	fun recreate(type: Class<*>, original: Any): Any {
		// The compiler declares one field per captured value, in the order of the constructor parameters.
		val captured = original.javaClass.declaredFields
			.filterNot { Modifier.isStatic(it.modifiers) }
			.map { field -> field.apply { isAccessible = true }.get(original) }
		val constructor = type.declaredConstructors.single().apply { isAccessible = true }
		return try {
			constructor.newInstance(*captured.toTypedArray())
		} catch (e: IllegalArgumentException) {
			throw IllegalStateException("What the lambda ${type.name} captures has changed; reopen the UI to pick it up.", e)
		}
	}
}
