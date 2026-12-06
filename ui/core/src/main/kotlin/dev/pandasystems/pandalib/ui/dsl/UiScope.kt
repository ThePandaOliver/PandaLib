package dev.pandasystems.pandalib.ui.dsl

import dev.pandasystems.pandalib.ui.dev.SourceTrace
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.state.DisposableEffectResult
import dev.pandasystems.pandalib.ui.state.DisposableEffectScope
import dev.pandasystems.pandalib.ui.state.RememberObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@UiDsl
interface UiScope {
	/** Value of this local at the current point of the composition. */
	val <T> CompositionLocal<T>.current: T

	fun CompositionLocalProvider(vararg values: ProvidedValue<*>, content: UiScope.() -> Unit)

	fun <T> remember(calculation: () -> T): T

	fun <T> remember(vararg keys: Any?, calculation: () -> T): T

	fun key(key: Any?, block: UiScope.() -> Unit)

	fun DisposableEffect(vararg keys: Any?, effect: DisposableEffectScope.() -> DisposableEffectResult)

	fun LaunchedEffect(vararg keys: Any?, block: suspend CoroutineScope.() -> Unit)

	fun SideEffect(effect: () -> Unit)

	fun emitNode(
		typeKey: Any,
		modifier: Modifier = Modifier,
		measurePolicy: MeasurePolicy = UiNode.EmptyMeasurePolicy,
		update: (UiNode) -> Unit = {}
	): UiNode

	fun emitGroup(
		typeKey: Any,
		modifier: Modifier = Modifier,
		measurePolicy: MeasurePolicy,
		update: (UiNode) -> Unit = {},
		content: UiScope.() -> Unit
	): UiNode
}

internal data class CompositeKey(
	val parts: List<Any?>,
	val occurrence: Int
)

internal class UiScopeImpl(
	private val scope: RecomposeScope
) : UiScope {
	private var locals: Map<CompositionLocal<*>, Any?> = scope.locals

	private val existingChildren = scope.node.children.toList()
	private val existingUnkeyed = existingChildren.filter { it.key == null }
	private val existingKeyed = LinkedHashMap<Any, UiNode>().apply {
		for (child in existingChildren) {
			val k = child.key
			if (k != null) {
				put(k, child)
			}
		}
	}

	private val existingChildScopesByNode = LinkedHashMap<UiNode, RecomposeScope>().apply {
		for (childScope in scope.childScopes) {
			put(childScope.node, childScope)
		}
	}

	private val newChildren = ArrayList<UiNode>()
	private val newChildScopes = ArrayList<RecomposeScope>()
	private val matchedOldNodes = HashSet<UiNode>()

	private var unkeyedCursor = 0
	private val keyStack = ArrayList<Any?>()
	private val slotStack = ArrayList<SlotStorage>().apply { add(scope.unkeyedSlots) }
	private val slotKeyOccurrenceCounters = HashMap<List<Any?>, Int>()
	private val nodeKeyOccurrenceCounters = HashMap<List<Any?>, Int>()

	@Suppress("UNCHECKED_CAST")
	override val <T> CompositionLocal<T>.current: T
		get() = if (locals.containsKey(this)) locals[this] as T else default

	override fun CompositionLocalProvider(vararg values: ProvidedValue<*>, content: UiScope.() -> Unit) {
		val previous = locals
		locals = previous + values.associate { it.local to it.value }
		try {
			content()
		} finally {
			locals = previous
		}
	}

	override fun <T> remember(calculation: () -> T): T =
		slotStack.last().remember(emptyArray(), calculation)

	override fun <T> remember(vararg keys: Any?, calculation: () -> T): T =
		slotStack.last().remember(keys, calculation)

	override fun key(key: Any?, block: UiScope.() -> Unit) {
		keyStack.add(key)
		val stackSnapshot = keyStack.toList()
		val occurrence = slotKeyOccurrenceCounters.merge(stackSnapshot, 1, Int::plus)!! - 1
		val storageKey = CompositeKey(stackSnapshot, occurrence)
		val keyedStorage = scope.acquireKeyedStorage(storageKey)
		slotStack.add(keyedStorage)
		try {
			block()
		} finally {
			slotStack.removeAt(slotStack.size - 1)
			keyStack.removeAt(keyStack.size - 1)
		}
	}

	override fun DisposableEffect(
		vararg keys: Any?,
		effect: DisposableEffectScope.() -> DisposableEffectResult
	) {
		remember(*keys) {
			DisposableEffectImpl(effect)
		}
	}

	override fun LaunchedEffect(
		vararg keys: Any?,
		block: suspend CoroutineScope.() -> Unit
	) {
		val coroutineScope = scope.host.coroutineScope
		remember(*keys) {
			LaunchedEffectImpl(coroutineScope, block)
		}
	}

	override fun SideEffect(effect: () -> Unit) {
		scope.host.recordSideEffect(effect)
	}

	override fun emitNode(
		typeKey: Any,
		modifier: Modifier,
		measurePolicy: MeasurePolicy,
		update: (UiNode) -> Unit
	): UiNode {
		val node = acquireChildNode(typeKey, measurePolicy)
		if (SourceTrace.capturing) SourceTrace.capture()?.let { node.debugSource = it }
		node.modifier = modifier
		node.measurePolicy = measurePolicy
		update(node)
		newChildren.add(node)
		return node
	}

	override fun emitGroup(
		typeKey: Any,
		modifier: Modifier,
		measurePolicy: MeasurePolicy,
		update: (UiNode) -> Unit,
		content: UiScope.() -> Unit
	): UiNode {
		val node = acquireChildNode(typeKey, measurePolicy)
		if (SourceTrace.capturing) SourceTrace.capture()?.let { node.debugSource = it }
		node.modifier = modifier
		node.measurePolicy = measurePolicy
		update(node)
		newChildren.add(node)

		val childScope = existingChildScopesByNode[node] ?: RecomposeScope(
			node = node,
			host = scope.host,
			depth = scope.depth + 1,
			parentScope = scope,
			siblingIndex = newChildScopes.size
		)
		childScope.locals = locals
		childScope.contentBlock = content
		newChildScopes.add(childScope)
		childScope.compose()

		return node
	}

	private fun acquireChildNode(typeKey: Any, measurePolicy: MeasurePolicy): UiNode {
		val explicitKey = nextResolvedNodeKey()
		if (explicitKey != null) {
			val existing = existingKeyed[explicitKey]
			if (existing != null && existing.typeKey == typeKey && existing !in matchedOldNodes) {
				matchedOldNodes.add(existing)
				return existing
			}
			return UiNode(typeKey = typeKey, key = explicitKey, measurePolicy = measurePolicy)
		}

		if (unkeyedCursor < existingUnkeyed.size) {
			val candidate = existingUnkeyed[unkeyedCursor]
			unkeyedCursor++
			if (candidate.typeKey == typeKey && candidate !in matchedOldNodes) {
				matchedOldNodes.add(candidate)
				return candidate
			}
		}
		return UiNode(typeKey = typeKey, key = null, measurePolicy = measurePolicy)
	}

	private fun nextResolvedNodeKey(): CompositeKey? {
		if (keyStack.isEmpty()) return null
		val stackSnapshot = keyStack.toList()
		val occurrence = nodeKeyOccurrenceCounters.merge(stackSnapshot, 1, Int::plus)!! - 1
		return CompositeKey(stackSnapshot, occurrence)
	}

	fun finishChildren() {
		for ((oldNode, oldScope) in existingChildScopesByNode) {
			if (oldNode !in matchedOldNodes) {
				oldScope.dispose()
			}
		}
		scope.childScopes.clear()
		scope.childScopes.addAll(newChildScopes)
		scope.node.replaceChildren(newChildren)
	}
}

private class DisposableEffectImpl(
	private val effect: DisposableEffectScope.() -> DisposableEffectResult
) : RememberObserver {
	private var onDispose: DisposableEffectResult? = null

	override fun onRemembered() {
		onDispose = DisposableEffectScope().effect()
	}

	override fun onForgotten() {
		onDispose?.dispose()
		onDispose = null
	}

	override fun onAbandoned() = Unit
}

private class LaunchedEffectImpl(
	private val coroutineScope: CoroutineScope,
	private val block: suspend CoroutineScope.() -> Unit
) : RememberObserver {
	private var job: Job? = null

	override fun onRemembered() {
		job = coroutineScope.launch(block = block)
	}

	override fun onForgotten() {
		job?.cancel()
		job = null
	}

	override fun onAbandoned() = Unit
}
