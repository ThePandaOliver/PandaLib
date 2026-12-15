package dev.pandasystems.pandalib.config.engine

import dev.pandasystems.pandalib.config.ConfigSpec
import dev.pandasystems.pandalib.config.effectiveVersion
import dev.pandasystems.pandalib.config.handle.createConfigHandle
import dev.pandasystems.pandalib.config.migration.ConfigMigrationEvent

internal object ConfigCommitter {
    fun commit(
        specs: List<ConfigSpec<*>>,
        results: Map<ConfigSpec<*>, ResolvedNode<*>>,
        consumedSources: Map<String, ConsumedSource>,
    ) {
        backupConsumedSources(consumedSources.values)
        persistTargets(specs, results)
        cleanupRetiredSources(specs, consumedSources.values)
        notifyMigrated(specs, results, consumedSources)
    }

    private fun backupConsumedSources(sources: Collection<ConsumedSource>) {
        for (consumed in sources) {
            if (consumed.shouldBackup) {
                consumed.store.backup("v${consumed.fileVersion}", consumed.rawBytes)
            }
        }
    }

    private fun persistTargets(
        specs: List<ConfigSpec<*>>,
        results: Map<ConfigSpec<*>, ResolvedNode<*>>,
    ) {
        for (spec in specs) {
            val resolved = results.getValue(spec)
            if (resolved.needsWrite) {
                createConfigHandle(spec, resolved.value).persistCurrent()
            }
        }
    }

    private fun cleanupRetiredSources(
        specs: List<ConfigSpec<*>>,
        sources: Collection<ConsumedSource>,
    ) {
        val activeStoreIds = specs.map { it.store.id }.toSet()
        for (consumed in sources) {
            if (consumed.store.id !in activeStoreIds) {
                consumed.store.delete()
            }
        }
    }

    private fun notifyMigrated(
        specs: List<ConfigSpec<*>>,
        results: Map<ConfigSpec<*>, ResolvedNode<*>>,
        consumedSources: Map<String, ConsumedSource>,
    ) {
        for (spec in specs) {
            val resolved = results.getValue(spec)
            if (!resolved.migrated) continue
            val backedUp = resolved.sourceStoreIds.any { id -> consumedSources[id]?.shouldBackup == true }
            spec.onMigrated?.invoke(
                ConfigMigrationEvent(
                    fromVersion = resolved.fromVersion,
                    toVersion = spec.effectiveVersion,
                    executedSteps = resolved.steps,
                    backedUp = backedUp,
                ),
            )
        }
    }
}
