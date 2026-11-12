package dev.pandasystems.pandalib.core.event

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

fun interface EventListener<T> {
    fun onEvent(context: T)
}

interface Event<T> {
    fun subscribe(listener: EventListener<T>): Subscription
    operator fun invoke(context: T): T
}

fun interface Subscription {
    fun unsubscribe()
}

fun <T> platformEvent(
    onSubscribe: (listener: EventListener<T>) -> Subscription,
    onInvoke: (context: T) -> T,
): Event<T> = object : Event<T> {
    override fun subscribe(listener: EventListener<T>): Subscription {
        val subscription = onSubscribe(listener)
        return Subscription {
            subscription.unsubscribe()
        }
    }

    override fun invoke(context: T): T = onInvoke(context)
}

fun <T> event(): Event<T> {
    val listeners = CopyOnWriteArrayList<EventListener<T>>()

    return object : Event<T> {
        override fun subscribe(listener: EventListener<T>): Subscription {
            listeners += listener
            val subscribed = AtomicBoolean(true)
            return Subscription {
                if (subscribed.compareAndSet(true, false)) {
                    listeners -= listener
                }
            }
        }

        override fun invoke(context: T): T {
            listeners.forEach { it.onEvent(context) }
            return context
        }
    }
}
