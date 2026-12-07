package dev.pandasystems.pandalib.ui.dsl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.inspector.Inspection
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.inspector.inspectComposition
import dev.pandasystems.pandalib.ui.node.Measurable
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.MeasureResult
import dev.pandasystems.pandalib.ui.node.MeasureScope
import dev.pandasystems.pandalib.ui.node.UiApplier
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.unit.Constraints
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * A composition and the node tree it builds, with its own [Recomposer].
 *
 * Everything happens on the thread that creates it and calls [frame] and [layout], in the game the render thread.
 * Snapshot state may be written from any thread; the next [frame] picks the change up.
 *
 * If UI code throws, the composition is dead: the error is rethrown from here, and the host should be disposed.
 *
 * @param coroutineContext extra elements for effects. The dispatcher is always the host's own.
 */
class CompositionHost(
	coroutineContext: CoroutineContext = EmptyCoroutineContext,
	/** False for a composition that inspectors should not see, such as an inspector's own. */
	inspectable: Boolean = true,
	content: @Composable UiScope.() -> Unit
) {
	val navigationRegistry: NavigationHandlerRegistry = NavigationHandlerRegistry()

	val rootNode: UiNode = UiNode(RootTypeKey, RootMeasurePolicy).also { it.excludedFromInspection = !inspectable }

	private val hidden = !inspectable

	// Recording what source mapping needs costs a little, so only with an inspector around
	private val recordSource = inspectable && InspectorHooks.current != null
	private var compositionData: CompositionData? = null

	val frameClock: UiFrameClock = UiFrameClock()

	/** What killed this composition, or null while it is alive. */
	var failure: Throwable? = null
		private set

	private val dispatcher = UiDispatcher()
	private val job = Job()
	private val exceptionHandler = CoroutineExceptionHandler { _, error -> fail(error) }
	private val context = coroutineContext + dispatcher + job + exceptionHandler
	private val recomposer = Recomposer(context)
	private val composition = Composition(UiApplier(rootNode), recomposer)

	private val layoutObserver = SnapshotStateObserver { it() }
	private val onLayoutStateChanged: (CompositionHost) -> Unit = { it.rootNode.markNeedsLayout() }
	private var disposed = false
	private var inFrame = false
	private var disposeAfterFrame = false

	init {
		rootNode.compositionHost = this
		rootNode.attach()
		layoutObserver.start()
		// Undispatched, so the recomposer is watching state before any of it can change.
		CoroutineScope(context + frameClock).launch(start = CoroutineStart.UNDISPATCHED) {
			try {
				recomposer.runRecomposeAndApplyChanges()
			} catch (e: CancellationException) {
				throw e
			} catch (e: Throwable) {
				fail(e)
			}
		}
		try {
			InspectorHooks.hidden(hidden) {
				composition.setContent {
					if (recordSource) currentComposer.collectParameterInformation()
					compositionData = currentComposer.compositionData
					CompositionLocalProvider(LocalNavigationRegistry provides navigationRegistry) {
						UiScopeInstance.content()
					}
				}
				dispatcher.flush()
			}
			rethrowFailure()
		} catch (e: Throwable) {
			dispose()
			throw e
		}
	}

	private fun fail(error: Throwable) {
		if (failure == null) failure = error
	}

	private fun rethrowFailure() {
		failure?.let { throw it }
	}

	/** Runs one frame: applies state changes, recomposes, advances animations and runs effects. */
	fun frame(timeNanos: Long = System.nanoTime()) {
		if (disposed || inFrame) return
		rethrowFailure()
		inFrame = true
		try {
			Snapshot.sendApplyNotifications()
			if (frameClock.advance(timeNanos)) recomposer.resumeCompositionFrameClock() else recomposer.pauseCompositionFrameClock()
			InspectorHooks.hidden(hidden) {
				dispatcher.flush()
				frameClock.sendFrame()
				dispatcher.flush()
			}
		} finally {
			inFrame = false
			if (disposeAfterFrame) dispose()
		}
		rethrowFailure()
	}

	/** Runs a [frame] and says whether it changed anything in the composition. */
	fun recomposeIfNeeded(): Boolean {
		if (disposed) return false
		val before = recomposer.changeCount
		frame()
		return recomposer.changeCount != before
	}

	fun layout(width: Int, height: Int) {
		layout(Constraints.fixed(width.coerceAtLeast(0), height.coerceAtLeast(0)))
	}

	/** Runs a [frame], then measures and places the tree if it changed or [constraints] did. */
	fun layout(constraints: Constraints) {
		if (disposed) return
		frame()
		measure(constraints)
	}

	/** Measures and places without running a frame. */
	fun measure(constraints: Constraints) {
		if (disposed || (!rootNode.needsLayout && rootNode.lastConstraints == constraints)) return
		InspectorHooks.hidden(hidden) {
			layoutObserver.observeReads(this, onLayoutStateChanged) {
				rootNode.measure(constraints)
				rootNode.placeAt(0, 0)
			}
			InspectorHooks.current?.onLayoutPass(rootNode)
		}
	}

	/**
	 * The composable calls behind the nodes, for inspectors. Null unless [InspectorHooks] were installed when this
	 * composition was created. Walks the whole composition, so call it when something changed, not every frame.
	 */
	fun inspect(): Inspection? = if (disposed || !recordSource) null else compositionData?.let(::inspectComposition)

	/** Safe to call from UI code: during a frame it takes effect when the frame ends. */
	fun dispose() {
		if (disposed) return
		if (inFrame) {
			disposeAfterFrame = true
			return
		}
		disposed = true
		layoutObserver.stop()
		layoutObserver.clear()
		try {
			composition.dispose()
		} finally {
			recomposer.cancel()
			// Lets cancelled effects run their `finally` blocks.
			dispatcher.flush()
			job.cancel()
			dispatcher.flush()
			rootNode.detach()
			navigationRegistry.clear()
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
