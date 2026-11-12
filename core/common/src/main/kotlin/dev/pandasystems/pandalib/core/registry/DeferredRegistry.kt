package dev.pandasystems.pandalib.core.registry

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey

fun interface RegistryEntryFactory<T : Any, out I : T> {
    fun create(key: ResourceKey<T>): I
}

interface DeferredRegistry<T : Any> {
    fun <I : T> register(key: Identifier, provider: RegistryEntryFactory<T, I>): DeferredObject<I>

    fun finalizeRegistration()

    companion object {
        @JvmStatic
        fun <T : Any> create(registry: Registry<T>): DeferredRegistry<T> =
            create(registry.key())

        @JvmStatic
        fun <T : Any> create(registryKey: ResourceKey<out Registry<T>>): DeferredRegistry<T> =
            CorePlatforms.common.createRegistry(registryKey)
    }
}
