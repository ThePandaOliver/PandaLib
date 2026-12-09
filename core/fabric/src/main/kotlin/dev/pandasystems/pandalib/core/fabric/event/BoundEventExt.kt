package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.EventListener
import dev.pandasystems.pandalib.core.event.EventPriority
import dev.pandasystems.pandalib.core.event.Subscription
import dev.pandasystems.pandalib.core.event.platformEvent
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.handles.id
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicReference
import net.fabricmc.fabric.api.event.Event as FabricEvent

@PublishedApi
internal object FabricEventPhases {
	val SETUP: Identifier = id("pandalib", "setup")
	val HIGHEST: Identifier = id("pandalib", "highest")
	val HIGH: Identifier = id("pandalib", "high")
	val NORMAL: Identifier = FabricEvent.DEFAULT_PHASE
	val LOW: Identifier = id("pandalib", "low")
	val LOWEST: Identifier = id("pandalib", "lowest")

	private val configuredEvents = Collections.synchronizedSet(
		Collections.newSetFromMap(IdentityHashMap<FabricEvent<*>, Boolean>())
	)

	@PublishedApi
	internal fun ensurePhasesConfigured(event: FabricEvent<*>) {
		if (!configuredEvents.add(event)) return
		try {
			event.addPhaseOrdering(SETUP, HIGHEST)
			event.addPhaseOrdering(HIGHEST, HIGH)
			event.addPhaseOrdering(HIGH, NORMAL)
			event.addPhaseOrdering(NORMAL, LOW)
			event.addPhaseOrdering(LOW, LOWEST)
		} catch (_: UnsupportedOperationException) {
			// Some custom Fabric events do not support custom phases.
		}
	}

	@PublishedApi
	internal fun phaseFor(priority: EventPriority): Identifier = when (priority) {
		EventPriority.HIGHEST -> HIGHEST
		EventPriority.HIGH -> HIGH
		EventPriority.NORMAL -> NORMAL
		EventPriority.LOW -> LOW
		EventPriority.LOWEST -> LOWEST
	}
}

inline fun <reified E : Any, T> FabricEvent<E>.bindEvent(
	crossinline createListener: (subInvoker: (ctx: T) -> Unit) -> E,
	crossinline onInvoke: (ctx: T, eventInvoker: E) -> Unit,
): Event<T> = platformEvent(
	onSubscribe = { priority, originalListener ->
		val activeListener = AtomicReference<EventListener<T>?>(originalListener)

		val listenerWrapper: (T) -> Unit = { ctx ->
			activeListener.get()?.onEvent(ctx)
		}

		val listener = createListener(listenerWrapper)
		if (priority == EventPriority.NORMAL) {
			this.register(listener)
		} else {
			FabricEventPhases.ensurePhasesConfigured(this)
			try {
				this.register(FabricEventPhases.phaseFor(priority), listener)
			} catch (_: UnsupportedOperationException) {
				this.register(listener)
			}
		}

		Subscription {
			activeListener.set(null)
		}
	},
	onInvoke = { context ->
		onInvoke(context, this.invoker())
		context
	}
)

