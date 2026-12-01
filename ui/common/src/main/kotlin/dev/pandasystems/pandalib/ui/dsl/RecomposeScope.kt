package dev.pandasystems.pandalib.ui.dsl

import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.state.RememberObserver
import dev.pandasystems.pandalib.ui.state.SnapshotTracker
import dev.pandasystems.pandalib.ui.state.StateSubscription
import dev.pandasystems.pandalib.ui.state.SubscribableState

internal class SlotStorage {
	private val values = ArrayList<Any?>()
	private var cursor = 0

	fun resetCursor() {
		cursor = 0
	}

	@Suppress("UNCHECKED_CAST")
	fun <T> remember(keys: Array<out Any?>, calculation: () -> T): T {
		val index = cursor++
		if (index < values.size) {
			val existing = values[index] as? RememberedEntry
			if (existing != null && existing.keys.contentEquals(keys)) {
				return existing.value as T
			}
			// Keys changed: forget old value if it was a RememberObserver
			(existing?.value as? RememberObserver)?.onForgotten()
			val newValue = calculation()
			values[index] = RememberedEntry(keys.copyOf(), newValue)
			(newValue as? RememberObserver)?.onRemembered()
			return newValue
		} else {
			val newValue = calculation()
			values.add(RememberedEntry(keys.copyOf(), newValue))
			(newValue as? RememberObserver)?.onRemembered()
			return newValue
		}
	}

	fun forgetAll() {
		for (entry in values) {
			val remembered = (entry as? RememberedEntry)?.value
			(remembered as? RememberObserver)?.onForgotten()
		}
		values.clear()
		cursor = 0
	}

	private class RememberedEntry(
		val keys: Array<out Any?>,
		val value: Any?
	)
}

internal class RecomposeScope(
	val node: UiNode,
	val host: CompositionHost,
	val depth: Int,
	val parentScope: RecomposeScope? = null
) {
	val unkeyedSlots = SlotStorage()

	/** CompositionLocal values visible to this scope, set by the parent when it composes. */
	internal var locals: Map<CompositionLocal<*>, Any?> = emptyMap()
	val keyedSlots = LinkedHashMap<Any, SlotStorage>()
	private val visitedKeysThisPass = HashSet<Any>()

	private val stateSubscriptions = ArrayList<StateSubscription>()
	private val subscribedStates = HashSet<SubscribableState<*>>()

	var contentBlock: (UiScope.() -> Unit)? = null
		internal set

	@Volatile
	var dirty: Boolean = true
		internal set

	var disposed: Boolean = false
		private set

	internal val childScopes = ArrayList<RecomposeScope>()

	fun invalidate() {
		if (disposed || dirty) return
		dirty = true
		host.scheduleRecompose(this)
	}

	fun compose() {
		if (disposed) return
		val block = contentBlock ?: run {
			dirty = false
			return
		}

		dirty = false
		clearStateSubscriptions()
		unkeyedSlots.resetCursor()
		visitedKeysThisPass.clear()

		val uiScope = UiScopeImpl(this)

		SnapshotTracker.observeReads(
			onRead = { state ->
				if (subscribedStates.add(state)) {
					stateSubscriptions.add(state.addInvalidationListener(::invalidate))
				}
			},
			block = {
				uiScope.block()
			}
		)

		// Forget any keyed slot storages that were not visited in this pass
		val keyIterator = keyedSlots.entries.iterator()
		while (keyIterator.hasNext()) {
			val (k, storage) = keyIterator.next()
			if (k !in visitedKeysThisPass) {
				storage.forgetAll()
				keyIterator.remove()
			}
		}

		uiScope.finishChildren()
	}

	internal fun acquireKeyedStorage(compositeKey: Any): SlotStorage {
		visitedKeysThisPass.add(compositeKey)
		val storage = keyedSlots.getOrPut(compositeKey) { SlotStorage() }
		storage.resetCursor()
		return storage
	}

	private fun clearStateSubscriptions() {
		for (sub in stateSubscriptions) {
			sub.dispose()
		}
		stateSubscriptions.clear()
		subscribedStates.clear()
	}

	fun dispose() {
		if (disposed) return
		disposed = true
		clearStateSubscriptions()
		for (child in childScopes.toList()) {
			child.dispose()
		}
		childScopes.clear()
		unkeyedSlots.forgetAll()
		for (storage in keyedSlots.values) {
			storage.forgetAll()
		}
		keyedSlots.clear()
	}
}
