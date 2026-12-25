package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.EventPriority
import dev.pandasystems.pandalib.core.event.Subscription
import dev.pandasystems.pandalib.core.event.platformEvent
import net.minecraftforge.eventbus.api.IEventBus
import java.util.function.Consumer
import net.minecraftforge.eventbus.api.Event as NeoForgeEvent
import net.minecraftforge.eventbus.api.EventPriority as NeoForgeEventPriority

@PublishedApi
internal fun EventPriority.toNeoForge(): NeoForgeEventPriority = when (this) {
	EventPriority.HIGHEST -> NeoForgeEventPriority.HIGHEST
	EventPriority.HIGH -> NeoForgeEventPriority.HIGH
	EventPriority.NORMAL -> NeoForgeEventPriority.NORMAL
	EventPriority.LOW -> NeoForgeEventPriority.LOW
	EventPriority.LOWEST -> NeoForgeEventPriority.LOWEST
}

inline fun <reified E : NeoForgeEvent, T> IEventBus.bindEvent(
	crossinline convertToCtx: (E) -> T,
	crossinline convertFromCtx: (T) -> E,
): Event<T> = platformEvent(
	onSubscribe = { priority, listener ->
		val consumer = Consumer<E> { e -> listener.onEvent(convertToCtx(e)) }
		this.addListener(priority.toNeoForge(), false, E::class.java, consumer)
		Subscription { this.unregister(consumer) }
	},
	onInvoke = { context ->
		val eventInstance = convertFromCtx(context)
		this.post(eventInstance)
		convertToCtx(eventInstance)
	}
)

inline fun <reified E : NeoForgeEvent, T> IEventBus.bindFilteredEvent(
	crossinline convertToCtx: (E) -> T?,
	crossinline onInvoke: (T) -> T = { it },
	crossinline afterListener: (E, T) -> Unit = { _, _ -> },
): Event<T> = platformEvent(
	onSubscribe = { priority, listener ->
		val consumer = Consumer<E> { e ->
			val ctx = convertToCtx(e) ?: return@Consumer
			listener.onEvent(ctx)
			afterListener(e, ctx)
		}
		this.addListener(priority.toNeoForge(), false, E::class.java, consumer)
		Subscription { this.unregister(consumer) }
	},
	onInvoke = { context -> onInvoke(context) }
)

inline fun <reified E : NeoForgeEvent, T> IEventBus.bindMultiEvent(
	crossinline expandToCtxs: (E, (T) -> Unit) -> Unit,
	crossinline onInvoke: (T) -> T = { it },
): Event<T> = platformEvent(
	onSubscribe = { priority, listener ->
		val consumer = Consumer<E> { e ->
			expandToCtxs(e) { ctx -> listener.onEvent(ctx) }
		}
		this.addListener(priority.toNeoForge(), false, E::class.java, consumer)
		Subscription { this.unregister(consumer) }
	},
	onInvoke = { context -> onInvoke(context) }
)

