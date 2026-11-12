package dev.pandasystems.pandalib.core.registry

import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import java.util.function.Supplier
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

fun interface BindListener<in T> {
    fun onBind(value: T)
}

interface DeferredObject<out T> : ReadOnlyProperty<Any?, T>, Supplier<@UnsafeVariance T> {
    val key: Identifier
    val isBound: Boolean

    override fun get(): T
    fun onBind(listener: BindListener<T>)

    operator fun invoke(): T = get()
    override fun getValue(thisRef: Any?, property: KProperty<*>): T = get()
}

class CompletableDeferredObject<T>(override val key: Identifier) : DeferredObject<T> {
    private var value: T? = null
    private val listeners = event<T>()

    @Volatile
    override var isBound: Boolean = false
        private set

    override fun get(): T {
        check(isBound) { "DeferredObject '$key' has not been bound yet." }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }

    override fun onBind(listener: BindListener<T>) {
        if (isBound) {
            listener.onBind(get())
        } else {
            listeners.subscribe { listener.onBind(it) }
        }
    }

    fun bind(boundValue: T) {
        check(!isBound) { "DeferredObject '$key' is already bound." }
        value = boundValue
        isBound = true
        listeners(boundValue)
    }
}
