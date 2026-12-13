package dev.pandasystems.pandalib.config.handle

interface ConfigHandle<T> {
    val value: T

    val version: Int?

    val schemaReference: String?

    fun reload(): T

    fun save()

    fun update(transform: (T) -> T): T
}
