package dev.pandasystems.pandalib.ui.state

import java.util.concurrent.CopyOnWriteArraySet
import kotlin.reflect.KProperty

interface State<out T> {
	val value: T
}

interface MutableState<T> : State<T> {
	override var value: T
	operator fun component1(): T = value
	operator fun component2(): (T) -> Unit = { value = it }
}

operator fun <T> State<T>.getValue(thisObj: Any?, property: KProperty<*>): T = value

operator fun <T> MutableState<T>.setValue(thisObj: Any?, property: KProperty<*>, value: T) {
	this.value = value
}

fun interface MutationPolicy<T> {
	fun equivalent(a: T, b: T): Boolean
}

fun <T> structuralEqualityPolicy(): MutationPolicy<T> = MutationPolicy { a, b -> a == b }

fun <T> referentialEqualityPolicy(): MutationPolicy<T> = MutationPolicy { a, b -> a === b }

fun <T> neverEqualPolicy(): MutationPolicy<T> = MutationPolicy { _, _ -> false }

fun interface StateSubscription {
	fun dispose()
}

internal interface SubscribableState<out T> : State<T> {
	fun addInvalidationListener(listener: () -> Unit): StateSubscription
}

internal object SnapshotTracker {
	private val observerStack = ThreadLocal.withInitial { ArrayList<((SubscribableState<*>) -> Unit)?>() }

	fun <R> observeReads(onRead: (SubscribableState<*>) -> Unit, block: () -> R): R {
		val stack = observerStack.get()
		stack.add(onRead)
		return try {
			block()
		} finally {
			stack.removeAt(stack.size - 1)
		}
	}

	fun <R> withoutReadObservation(block: () -> R): R {
		val stack = observerStack.get()
		stack.add(null)
		return try {
			block()
		} finally {
			stack.removeAt(stack.size - 1)
		}
	}

	fun recordRead(state: SubscribableState<*>) {
		val stack = observerStack.get()
		if (stack.isNotEmpty()) {
			stack[stack.size - 1]?.invoke(state)
		}
	}
}

private class MutableStateImpl<T>(
	initialValue: T,
	private val policy: MutationPolicy<T>
) : MutableState<T>, SubscribableState<T> {
	@Volatile
	private var currentValue: T = initialValue
	private val listeners = CopyOnWriteArraySet<() -> Unit>()

	override var value: T
		get() {
			SnapshotTracker.recordRead(this)
			return currentValue
		}
		set(newValue) {
			val changed = synchronized(this) {
				if (policy.equivalent(currentValue, newValue)) {
					false
				} else {
					currentValue = newValue
					true
				}
			}
			if (changed) {
				for (listener in listeners) {
					listener()
				}
			}
		}

	override fun addInvalidationListener(listener: () -> Unit): StateSubscription {
		listeners.add(listener)
		return StateSubscription { listeners.remove(listener) }
	}
}

private class DerivedStateImpl<T>(
	private val policy: MutationPolicy<T>,
	private val calculation: () -> T
) : SubscribableState<T> {
	private val lock = Any()
	private val listeners = CopyOnWriteArraySet<() -> Unit>()
	private val sourceSubscriptions = ArrayList<StateSubscription>()

	@Volatile
	private var initialized = false

	@Volatile
	private var dirty = true

	@Volatile
	private var cachedValue: T? = null

	override val value: T
		get() {
			SnapshotTracker.recordRead(this)
			if (dirty || !initialized) {
				recompute()
			}
			@Suppress("UNCHECKED_CAST")
			return cachedValue as T
		}

	private fun recompute(): Boolean {
		val newSubscriptions = LinkedHashSet<SubscribableState<*>>()
		val nextValue = SnapshotTracker.observeReads(
			onRead = { state ->
				if (state !== this) {
					newSubscriptions.add(state)
				}
			},
			block = calculation
		)
		return synchronized(lock) {
			clearSourceSubscriptions()
			for (source in newSubscriptions) {
				sourceSubscriptions.add(source.addInvalidationListener(::onDependencyInvalidated))
			}
			val wasInitialized = initialized
			val previous = cachedValue
			cachedValue = nextValue
			initialized = true
			dirty = false
			@Suppress("UNCHECKED_CAST")
			!wasInitialized || !policy.equivalent(previous as T, nextValue)
		}
	}

	private fun onDependencyInvalidated() {
		if (listeners.isEmpty()) {
			dirty = true
			return
		}
		if (recompute()) {
			for (listener in listeners) {
				listener()
			}
		}
	}

	private fun clearSourceSubscriptions() {
		for (sub in sourceSubscriptions) {
			sub.dispose()
		}
		sourceSubscriptions.clear()
	}

	override fun addInvalidationListener(listener: () -> Unit): StateSubscription {
		if (!initialized || dirty) {
			recompute()
		}
		listeners.add(listener)
		return StateSubscription {
			listeners.remove(listener)
			if (listeners.isEmpty()) {
				synchronized(lock) {
					clearSourceSubscriptions()
					dirty = true
				}
			}
		}
	}
}

fun <T> mutableStateOf(
	value: T,
	policy: MutationPolicy<T> = structuralEqualityPolicy()
): MutableState<T> = MutableStateImpl(value, policy)

fun <T> derivedStateOf(
	policy: MutationPolicy<T> = structuralEqualityPolicy(),
	calculation: () -> T
): State<T> = DerivedStateImpl(policy, calculation)
