package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.engine.ConfigCommitter
import dev.pandasystems.pandalib.config.engine.ConfigResolver
import dev.pandasystems.pandalib.config.engine.ResolvedNode
import dev.pandasystems.pandalib.config.handle.ConfigHandle
import dev.pandasystems.pandalib.config.handle.DefaultConfigHandle
import dev.pandasystems.pandalib.config.handle.createConfigHandle
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import java.util.*

object ConfigEngine {
    inline fun <reified T> load(
        store: ConfigStore,
        noinline default: () -> T,
        codec: ConfigCodec = JsonConfigCodec(),
        serializer: KSerializer<T> = serializer(),
        version: Int? = null,
        noinline block: ConfigSpecBuilder<T>.() -> Unit = {},
    ): ConfigHandle<T> = load(
        configSpec(
            store = store,
            default = default,
            codec = codec,
            serializer = serializer,
            version = version,
            block = block,
        ),
    )

    fun <T> load(spec: ConfigSpec<T>): ConfigHandle<T> = loadAll(spec)[spec]

    fun loadAll(vararg specs: ConfigSpec<*>): LoadedConfigs = loadAll(specs.toList())

    fun loadAll(specs: Collection<ConfigSpec<*>>): LoadedConfigs {
        val specList = specs.toList()
        val seenSpecs = Collections.newSetFromMap(IdentityHashMap<ConfigSpec<*>, Boolean>())
        val seenStoreIds = hashSetOf<String>()
        for (spec in specList) {
            require(seenSpecs.add(spec)) { "Duplicate ConfigSpec passed to loadAll" }
            require(seenStoreIds.add(spec.store.id)) {
                "Multiple active ConfigSpecs target the same store '${spec.store.id}'"
            }
        }

        val handlesBySpec = LinkedHashMap<ConfigSpec<*>, DefaultConfigHandle<*>>()
        val resolved = resolveAndCommit(specList)
        for (spec in specList) {
            handlesBySpec[spec] = createConfigHandle(spec, resolved.getValue(spec).value)
        }
        return LoadedConfigs(specList, handlesBySpec)
    }

    internal fun reloadSpecsInPlace(
        specs: List<ConfigSpec<*>>,
        handlesBySpec: Map<ConfigSpec<*>, DefaultConfigHandle<*>>,
    ) {
        val resolved = resolveAndCommit(specs)
        for (spec in specs) {
            @Suppress("UNCHECKED_CAST")
            val handle = handlesBySpec.getValue(spec) as DefaultConfigHandle<Any?>
            handle.setCurrentValue(resolved.getValue(spec).value)
        }
    }

    internal fun <T> reloadSingle(spec: ConfigSpec<T>): T {
        val resolved = resolveAndCommit(listOf(spec))
        @Suppress("UNCHECKED_CAST")
        return resolved.getValue(spec).value as T
    }

    private fun resolveAndCommit(specs: List<ConfigSpec<*>>): Map<ConfigSpec<*>, ResolvedNode<*>> {
        if (specs.isEmpty()) return emptyMap()
        val resolver = ConfigResolver()
        val results = resolver.resolveAll(specs)
        ConfigCommitter.commit(specs, results, resolver.consumedSources)
        return results
    }
}
