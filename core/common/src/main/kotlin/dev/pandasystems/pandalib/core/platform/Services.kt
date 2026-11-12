package dev.pandasystems.pandalib.core.platform

import java.util.ServiceLoader
import java.util.concurrent.ConcurrentHashMap
import kotlin.properties.ReadOnlyProperty

object Services {
    private val overrides = ConcurrentHashMap<Class<*>, Any>()
    private val cached = ConcurrentHashMap<Class<*>, Any>()

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(serviceClass: Class<T>): T {
        overrides[serviceClass]?.let { return it as T }
        cached[serviceClass]?.let { return it as T }
        val loaded = load(serviceClass)
        val existing = cached.putIfAbsent(serviceClass, loaded)
        return (existing ?: loaded) as T
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> load(serviceClass: Class<T>): T {
        overrides[serviceClass]?.let { return it as T }
        return ServiceLoader.load(serviceClass, serviceClass.classLoader)
            .findFirst()
            .orElseThrow {
                IllegalStateException(
                    "Missing platform implementation for ${serviceClass.name}. " +
                        "Ensure the corresponding Fabric or NeoForge module is present on the classpath."
                )
            }
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> loadOrNull(serviceClass: Class<T>): T? {
        overrides[serviceClass]?.let { return it as T }
        return ServiceLoader.load(serviceClass, serviceClass.classLoader)
            .findFirst()
            .orElse(null)
    }

    @JvmStatic
    fun <T : Any> registerOverride(serviceClass: Class<T>, instance: T) {
        overrides[serviceClass] = instance
    }

    @JvmStatic
    fun clearOverride(serviceClass: Class<*>) {
        overrides.remove(serviceClass)
    }

    inline fun <reified T : Any> get(): T = get(T::class.java)

    inline fun <reified T : Any> load(): T = load(T::class.java)

    inline fun <reified T : Any> loadOrNull(): T? = loadOrNull(T::class.java)
}

inline fun <reified T : Any> platformService(): ReadOnlyProperty<Any?, T> =
    ReadOnlyProperty { _, _ -> Services.get(T::class.java) }

inline fun <reified T : Any> loadService(): T = Services.load()

inline fun <reified T : Any> loadServiceOrNull(): T? = Services.loadOrNull()
