package dev.pandasystems.pandalib.config.handle

import dev.pandasystems.pandalib.config.ConfigEngine
import dev.pandasystems.pandalib.config.ConfigSpec
import dev.pandasystems.pandalib.config.codecs.activeSerializerFor
import kotlinx.serialization.KSerializer

internal class DefaultConfigHandle<T>(
    private val spec: ConfigSpec<T>,
    initialValue: T,
) : ConfigHandle<T> {
    private var currentValue: T = initialValue

    private val activeSerializer: KSerializer<T> = activeSerializerFor(spec.serializer, spec.versioning)

    override val value: T
        get() = currentValue

    override val version: Int?
        get() = spec.version

    override fun reload(): T {
        currentValue = ConfigEngine.reloadSingle(spec)
        return currentValue
    }

    override fun save() {
        persistCurrent()
    }

    override fun update(transform: (T) -> T): T {
        currentValue = transform(currentValue)
        return currentValue
    }

    internal fun setCurrentValue(value: T) {
        currentValue = value
    }

    internal fun persistCurrent() {
        spec.store.writeAtomically(spec.codec.encode(activeSerializer, currentValue))
    }
}

internal fun <T> createConfigHandle(spec: ConfigSpec<T>, value: Any?): DefaultConfigHandle<T> {
    @Suppress("UNCHECKED_CAST")
    return DefaultConfigHandle(spec = spec, initialValue = value as T)
}
