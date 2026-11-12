package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.Subscription
import dev.pandasystems.pandalib.core.event.platformEvent
import net.neoforged.bus.api.IEventBus
import java.util.function.Consumer
import net.neoforged.bus.api.Event as NeoForgeEvent

inline fun <reified E : NeoForgeEvent, T> IEventBus.bindEvent(
	crossinline convertToCtx: (E) -> T,
	crossinline convertFromCtx: (T) -> E
): Event<T> = platformEvent(
	onSubscribe = { listener ->
		val consumer = Consumer<E> { e -> listener.onEvent(convertToCtx(e)) }
		this.addListener(E::class.java, consumer)
		Subscription { this.unregister(consumer) }
	},
	onInvoke = { context ->
		val eventInstance = convertFromCtx(context)
		convertToCtx(this.post(eventInstance))
	}
)
