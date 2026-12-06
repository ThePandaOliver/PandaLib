package dev.pandasystems.pandalib.ui.dsl

import dev.pandasystems.pandalib.ui.node.Measurable
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.MeasureResult
import dev.pandasystems.pandalib.ui.node.MeasureScope
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.unit.Constraints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext

class CompositionHost(
	coroutineContext: CoroutineContext = Dispatchers.Default,
	private val onInvalidated: (() -> Unit)? = null,
	/** Remembered values carried over from the composition this one replaces (hot reload). */
	internal val restoredState: RememberSnapshot? = null,
	content: UiScope.() -> Unit
) {
	private val rootJob = SupervisorJob()
	internal val coroutineScope: CoroutineScope = CoroutineScope(coroutineContext + rootJob)

	val navigationRegistry: NavigationHandlerRegistry = NavigationHandlerRegistry()

	val rootNode: UiNode = UiNode(
		typeKey = RootTypeKey,
		measurePolicy = RootMeasurePolicy
	)

	private val rootScope: RecomposeScope = RecomposeScope(
		node = rootNode,
		host = this,
		depth = 0
	).apply {
		locals = mapOf(LocalNavigationRegistry to navigationRegistry)
		contentBlock = content
	}

	private val dirtyScopes = ConcurrentLinkedQueue<RecomposeScope>()
	private val pendingSideEffects = ArrayList<() -> Unit>()
	private var disposed = false

	init {
		rootNode.attach()
		rootScope.compose()
		flushSideEffects()
	}

	internal fun scheduleRecompose(scope: RecomposeScope) {
		if (disposed) return
		dirtyScopes.add(scope)
		onInvalidated?.invoke()
	}

	internal fun recordSideEffect(effect: () -> Unit) {
		pendingSideEffects.add(effect)
	}

	fun recomposeIfNeeded(): Boolean {
		if (disposed) return false
		val batch = ArrayList<RecomposeScope>()
		while (true) {
			val scope = dirtyScopes.poll() ?: break
			if (!scope.disposed && scope.dirty) {
				batch.add(scope)
			}
		}
		if (batch.isEmpty()) return false

		// Sort top-down by depth so parent recompositions execute before descendants
		batch.sortBy { it.depth }
		var recomposedAny = false
		for (scope in batch) {
			if (!scope.disposed && scope.dirty) {
				scope.compose()
				recomposedAny = true
			}
		}
		flushSideEffects()
		return recomposedAny
	}

	fun layout(width: Int, height: Int) {
		layout(Constraints.fixed(width.coerceAtLeast(0), height.coerceAtLeast(0)))
	}

	fun layout(constraints: Constraints) {
		recomposeIfNeeded()
		if (rootNode.needsLayout || rootNode.lastConstraints != constraints) {
			rootNode.measure(constraints)
			rootNode.placeAt(0, 0)
		}
	}

	/**
	 * Marks every scope dirty so the next [recomposeIfNeeded] re-runs all UI code, keeping state. Used after a
	 * HotSwap redefined the classes the content lambdas live in.
	 */
	fun invalidateAll() {
		if (disposed) return
		rootScope.invalidateTree()
	}

	/** Captures the remembered values of this composition so a replacement composition can reuse them. */
	fun captureRememberedState(isTransferable: (Any?) -> Boolean): RememberSnapshot {
		val scopes = LinkedHashMap<List<ScopeId>, ScopeSlots>()
		rootScope.collectRemembered(scopes, isTransferable)
		return RememberSnapshot(scopes)
	}

	fun dispose() {
		if (disposed) return
		disposed = true
		dirtyScopes.clear()
		pendingSideEffects.clear()
		rootScope.dispose()
		rootNode.detach()
		navigationRegistry.clear()
		coroutineScope.cancel()
	}

	private fun flushSideEffects() {
		if (pendingSideEffects.isEmpty()) return
		val effects = pendingSideEffects.toList()
		pendingSideEffects.clear()
		for (effect in effects) {
			effect()
		}
	}

	private object RootTypeKey

	private object RootMeasurePolicy : MeasurePolicy {
		override fun MeasureScope.measure(
			measurables: List<Measurable>,
			constraints: Constraints
		): MeasureResult {
			if (measurables.isEmpty()) {
				return layout(constraints.minWidth, constraints.minHeight) {}
			}
			val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
			val placeables = measurables.map { it.measure(childConstraints) }
			val width = placeables.maxOf { it.width }.coerceIn(constraints.minWidth, constraints.maxWidth)
			val height = placeables.maxOf { it.height }.coerceIn(constraints.minHeight, constraints.maxHeight)
			return layout(width, height) {
				for (placeable in placeables) {
					placeable.place(0, 0)
				}
			}
		}
	}
}
