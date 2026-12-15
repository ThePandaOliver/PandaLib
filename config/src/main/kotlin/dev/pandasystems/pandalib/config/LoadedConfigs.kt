package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.handle.ConfigHandle
import dev.pandasystems.pandalib.config.handle.DefaultConfigHandle

class LoadedConfigs internal constructor(
    private val specs: List<ConfigSpec<*>>,
    private val handlesBySpec: LinkedHashMap<ConfigSpec<*>, DefaultConfigHandle<*>>,
) {
    operator fun <T> get(spec: ConfigSpec<T>): ConfigHandle<T> {
        @Suppress("UNCHECKED_CAST")
        return handlesBySpec[spec] as? ConfigHandle<T>
            ?: throw NoSuchElementException("ConfigSpec is not registered in this LoadedConfigs")
    }

    val handles: List<ConfigHandle<*>>
        get() = handlesBySpec.values.toList()

    fun reloadAll() {
        ConfigEngine.reloadSpecsInPlace(specs, handlesBySpec)
    }

    fun saveAll() {
        handlesBySpec.values.forEach { it.save() }
    }
}
