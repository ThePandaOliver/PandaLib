package dev.pandasystems.pandalib.core.event

import java.util.EnumMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

enum class EventPriority {
	HIGHEST,
	HIGH,
	NORMAL,
	LOW,
	LOWEST,
}

interface Cancellable {
	var isCanceled: Boolean

	fun cancel() {
		isCanceled = true
	}
}

fun interface EventListener<T> {
	fun onEvent(context: T)
}

interface Event<T> {
	fun subscribe(listener: EventListener<T>): Subscription =
		subscribe(EventPriority.NORMAL, listener)

	fun subscribe(priority: EventPriority, listener: EventListener<T>): Subscription

	operator fun invoke(context: T): T
}

fun interface Subscription {
	fun unsubscribe()
}

fun <T> platformEvent(
	onSubscribe: (priority: EventPriority, listener: EventListener<T>) -> Subscription,
	onInvoke: (context: T) -> T,
): Event<T> = object : Event<T> {
	override fun subscribe(priority: EventPriority, listener: EventListener<T>): Subscription {
		val subscription = onSubscribe(priority, listener)
		return Subscription {
			subscription.unsubscribe()
		}
	}

	override fun invoke(context: T): T = onInvoke(context)
}

fun <T> event(): Event<T> {
	val buckets = EnumMap<EventPriority, CopyOnWriteArrayList<EventListener<T>>>(EventPriority::class.java).apply {
		for (priority in EventPriority.entries) {
			put(priority, CopyOnWriteArrayList())
		}
	}

	return object : Event<T> {
		override fun subscribe(priority: EventPriority, listener: EventListener<T>): Subscription {
			val bucket = buckets.getValue(priority)
			bucket += listener
			val subscribed = AtomicBoolean(true)
			return Subscription {
				if (subscribed.compareAndSet(true, false)) {
					bucket -= listener
				}
			}
		}

		override fun invoke(context: T): T {
			for (priority in EventPriority.entries) {
				buckets.getValue(priority).forEach { it.onEvent(context) }
			}
			return context
		}
	}
}

class StickyEvent<T>(
	private val lateContextFactory: () -> T,
) : Event<T> {
	private val lock = Any()
	private val buckets = EnumMap<EventPriority, MutableList<EventListener<T>>>(EventPriority::class.java).apply {
		for (priority in EventPriority.entries) {
			put(priority, mutableListOf())
		}
	}
	@Volatile
	private var dispatched = false

	val isDispatched: Boolean
		get() = dispatched

	override fun subscribe(priority: EventPriority, listener: EventListener<T>): Subscription {
		val shouldRunImmediately: Boolean
		val subscribed = AtomicBoolean(true)
		synchronized(lock) {
			if (dispatched) {
				shouldRunImmediately = true
			} else {
				shouldRunImmediately = false
				buckets.getValue(priority).add(listener)
			}
		}

		if (shouldRunImmediately) {
			listener.onEvent(lateContextFactory())
			return Subscription {}
		}

		return Subscription {
			if (subscribed.compareAndSet(true, false)) {
				synchronized(lock) {
					buckets.getValue(priority).remove(listener)
				}
			}
		}
	}

	fun dispatchOnce(context: T): Boolean {
		val snapshot: List<EventListener<T>>
		synchronized(lock) {
			if (dispatched) return false
			dispatched = true
			snapshot = EventPriority.entries.flatMap { priority ->
				buckets.getValue(priority).toList()
			}
			buckets.values.forEach(MutableList<EventListener<T>>::clear)
		}
		snapshot.forEach { it.onEvent(context) }
		return true
	}

	override fun invoke(context: T): T {
		val snapshot = synchronized(lock) {
			EventPriority.entries.flatMap { priority ->
				buckets.getValue(priority).toList()
			}
		}
		snapshot.forEach { it.onEvent(context) }
		return context
	}
}

