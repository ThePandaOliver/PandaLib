package dev.pandasystems.pandalib.ui.preview.engine

import dev.pandasystems.pandalib.ui.state.MutableState
import dev.pandasystems.pandalib.ui.state.State
import java.util.IdentityHashMap

/**
 * Whether a `remember`ed value can be handed to the rebuilt composition. Anything whose class was loaded by a
 * [ReloadLoader] would be a different class now, so it is dropped and recomputed.
 */
internal object RememberTransfer {
	fun isTransferable(value: Any?): Boolean = isTransferable(value, 0, IdentityHashMap())

	private fun isTransferable(value: Any?, depth: Int, seen: IdentityHashMap<Any, Boolean>): Boolean {
		if (value == null || depth > 8 || seen.put(value, true) != null) return true
		if (value.javaClass.classLoader is ReloadLoader) return false
		return when (value) {
			is MutableState<*> -> isTransferable(value.value, depth + 1, seen)
			is State<*> -> false
			is Collection<*> -> value.asSequence().take(1000).all { isTransferable(it, depth + 1, seen) }
			is Map<*, *> -> value.entries.asSequence().take(1000).all {
				isTransferable(it.key, depth + 1, seen) && isTransferable(it.value, depth + 1, seen)
			}
			is Array<*> -> value.asSequence().take(1000).all { isTransferable(it, depth + 1, seen) }
			else -> true
		}
	}
}
