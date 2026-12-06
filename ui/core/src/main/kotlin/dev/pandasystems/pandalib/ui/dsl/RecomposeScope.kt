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
		val site: Class<*> = (calculation as Any).javaClass
		val existing = values.getOrNull(index) as? RememberedEntry
		// Slots are found by position, which shifts when code is edited or a branch changes. The site check keeps a
		// value from being handed to a different `remember` call.
		if (existing != null && isSameSite(existing.site, site) && existing.keys.contentEquals(keys)) {
			if (existing.site !== site) values[index] = RememberedEntry(site, existing.keys, existing.value)
			return existing.value as T
		}
		// Nothing to reuse: forget the old value if it was a RememberObserver
		(existing?.value as? RememberObserver)?.onForgotten()
		val newValue = calculation()
		val entry = RememberedEntry(site, keys.copyOf(), newValue)
		if (index < values.size) values[index] = entry else values.add(entry)
		(newValue as? RememberObserver)?.onRemembered()
		return newValue
	}

	/** Entries that may be carried over a hot reload; effects and anything rejected by [isTransferable] become empty slots. */
	fun snapshot(isTransferable: (Any?) -> Boolean): List<RememberedEntry?> =
		values.map { entry ->
			(entry as? RememberedEntry)?.takeIf { it.value !is RememberObserver && isTransferable(it.value) }
		}

	fun preload(entries: List<RememberedEntry?>) {
		values.clear()
		values.addAll(entries)
	}

	fun forgetAll() {
		for (entry in values) {
			val remembered = (entry as? RememberedEntry)?.value
			(remembered as? RememberObserver)?.onForgotten()
		}
		values.clear()
		cursor = 0
	}

}

internal class RecomposeScope(
	val node: UiNode,
	val host: CompositionHost,
	val depth: Int,
	val parentScope: RecomposeScope? = null,
	siblingIndex: Int = 0
) {
	val unkeyedSlots = SlotStorage()

	/** Position of this scope in the composition tree (empty for the root). */
	internal val path: List<ScopeId> =
		if (parentScope == null) emptyList() else parentScope.path + ScopeId(
			typeName = node.typeKey.let { if (it is Class<*>) it.name else it::class.java.name },
			key = node.key,
			index = if (node.key == null) siblingIndex else -1
		)

	private val restoredKeyed: Map<Any, List<RememberedEntry?>>? =
		host.restoredState?.scopes?.get(path)?.also { unkeyedSlots.preload(it.unkeyed) }?.keyed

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

	fun invalidateTree() {
		invalidate()
		for (child in childScopes.toList()) {
			child.invalidateTree()
		}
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
		val storage = keyedSlots.getOrPut(compositeKey) {
			SlotStorage().also { created -> restoredKeyed?.get(compositeKey)?.let(created::preload) }
		}
		storage.resetCursor()
		return storage
	}

	internal fun collectRemembered(into: MutableMap<List<ScopeId>, ScopeSlots>, isTransferable: (Any?) -> Boolean) {
		into[path] = ScopeSlots(
			unkeyed = unkeyedSlots.snapshot(isTransferable),
			keyed = keyedSlots.mapValues { (_, storage) -> storage.snapshot(isTransferable) }
		)
		for (child in childScopes) {
			child.collectRemembered(into, isTransferable)
		}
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
