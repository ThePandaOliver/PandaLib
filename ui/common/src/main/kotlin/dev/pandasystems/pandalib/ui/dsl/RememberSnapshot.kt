package dev.pandasystems.pandalib.ui.dsl

/** Identifies a composition scope by its position in the tree, stable across a hot reload. */
internal data class ScopeId(
	val typeName: String,
	val key: Any?,
	val index: Int
)

internal class RememberedEntry(
	/** Class of the calculation that produced the value, which identifies the `remember` call; see [isSameSite]. */
	val site: Class<*>,
	val keys: Array<out Any?>,
	val value: Any?
)

internal class ScopeSlots(
	val unkeyed: List<RememberedEntry?>,
	val keyed: Map<Any, List<RememberedEntry?>>
)

/**
 * The `remember`ed values of a composition, captured just before a hot reload tears it down and handed to the
 * next composition, so values written directly in UI code survive the reload.
 */
class RememberSnapshot internal constructor(
	internal val scopes: Map<List<ScopeId>, ScopeSlots>
)

/**
 * Whether two calculation classes stand for the same `remember` call. Within one class loader that means the same
 * class. After a hot reload the class is a different one, so its name and result type are compared instead.
 */
internal fun isSameSite(old: Class<*>, new: Class<*>): Boolean {
	if (old === new) return true
	if (old.classLoader === new.classLoader) return false
	// Runtime generated lambda classes end in an address that differs every time.
	return old.name.substringBefore('/') == new.name.substringBefore('/') && resultType(old) == resultType(new)
}

private fun resultType(calculation: Class<*>): String? = runCatching {
	calculation.declaredMethods.firstOrNull { it.name == "invoke" && it.parameterCount == 0 && !it.isBridge }
		?.genericReturnType?.typeName
}.getOrNull()
