package dev.pandasystems.pandalib.ui.dsl

/** Identifies a composition scope by its position in the tree, stable across a hot reload. */
internal data class ScopeId(
	val typeName: String,
	val key: Any?,
	val index: Int
)

internal class RememberedEntry(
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
