package dev.pandasystems.pandalib.config.engine

import dev.pandasystems.pandalib.config.*
import dev.pandasystems.pandalib.config.codecs.activeSerializerFor
import dev.pandasystems.pandalib.config.codecs.internalDocumentJson
import dev.pandasystems.pandalib.config.migration.*
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.json.JsonObject
import java.util.*

internal class ConsumedSource(
    val store: ConfigStore,
    val rawBytes: ByteArray,
    val fileVersion: Int,
    var shouldBackup: Boolean,
)

internal data class ResolvedNode<T>(
    val value: T,
    val needsWrite: Boolean,
    val migrated: Boolean,
    val fromVersion: Int,
    val steps: List<Pair<Int, Int>>,
    val sourceStoreIds: Set<String>,
)

internal class ConfigResolver {
    private val resolvedCache = IdentityHashMap<ConfigNodeSpec<*>, ResolvedNode<*>?>()
    val consumedSources = LinkedHashMap<String, ConsumedSource>()

    fun resolveAll(specs: List<ConfigSpec<*>>): IdentityHashMap<ConfigSpec<*>, ResolvedNode<*>> {
        val results = IdentityHashMap<ConfigSpec<*>, ResolvedNode<*>>()
        for (spec in specs) {
            results[spec] = resolveActiveSpec(spec)
        }
        return results
    }

    private fun <T> resolveActiveSpec(spec: ConfigSpec<T>): ResolvedNode<T> =
        resolveNode(spec, isActiveRoot = true, backupRequested = spec.backupBeforeMigrate)
            ?: ResolvedNode(
                value = spec.default(),
                needsWrite = true,
                migrated = false,
                fromVersion = spec.effectiveVersion,
                steps = emptyList(),
                sourceStoreIds = emptySet(),
            )

    private fun <T> resolveNode(
        node: ConfigNodeSpec<T>,
        isActiveRoot: Boolean,
        backupRequested: Boolean,
    ): ResolvedNode<T>? {
        if (resolvedCache.containsKey(node)) {
            @Suppress("UNCHECKED_CAST")
            val cached = resolvedCache[node] as ResolvedNode<T>?
            if (cached != null && backupRequested) {
                cached.sourceStoreIds.forEach { storeId ->
                    consumedSources[storeId]?.let { it.shouldBackup = true }
                }
            }
            return cached
        }

        val result = computeNode(node, isActiveRoot, backupRequested)
        resolvedCache[node] = result
        return result
    }

    private fun <T> computeNode(
        node: ConfigNodeSpec<T>,
        isActiveRoot: Boolean,
        backupRequested: Boolean,
    ): ResolvedNode<T>? {
        if (!node.store.exists()) {
            return resolveFromAncestry(node, backupRequested)
        }

        val rawBytes = node.store.read()
        val versioning = node.versioning
        val sameStoreMaxVersion = collectProperAncestors(node)
            .filter { it.store.id == node.store.id }
            .maxOfOrNull { it.effectiveVersion }

        if (sameStoreMaxVersion == null && versioning == null) {
            val decoded = node.codec.decode(node.serializer, rawBytes)
            return buildUnchangedResult(node, decoded, rawBytes, 0, isActiveRoot, backupRequested)
        }

        val versionField = versioning?.versionField ?: DEFAULT_CONFIG_VERSION_FIELD
        val document = node.codec.parseDocument(rawBytes)
        val fileVersion = extractVersion(document, versionField)

        if (sameStoreMaxVersion != null && fileVersion <= sameStoreMaxVersion) {
            return resolveFromAncestry(node, backupRequested)
        }

        if (versioning == null) {
            val decoded = node.codec.decode(node.serializer, rawBytes)
            return buildUnchangedResult(node, decoded, rawBytes, 0, isActiveRoot, backupRequested)
        }

        return resolveVersionedDiskFile(
            node = node,
            versioning = versioning,
            rawBytes = rawBytes,
            document = document,
            fileVersion = fileVersion,
            isActiveRoot = isActiveRoot,
            backupRequested = backupRequested,
        )
    }

    private fun <T> resolveVersionedDiskFile(
        node: ConfigNodeSpec<T>,
        versioning: ResolvedVersioning,
        rawBytes: ByteArray,
        document: JsonObject,
        fileVersion: Int,
        isActiveRoot: Boolean,
        backupRequested: Boolean,
    ): ResolvedNode<T> = when {
        fileVersion == versioning.targetVersion -> {
            val decoded = node.codec.decode(activeSerializerFor(node.serializer, versioning), rawBytes)
            buildUnchangedResult(node, decoded, rawBytes, fileVersion, isActiveRoot, backupRequested)
        }

        fileVersion < versioning.targetVersion -> {
            val result = executeTreeMigrations(
                document = document,
                fromVersion = fileVersion,
                versioning = versioning,
                targetSerializer = node.serializer,
                serializersModule = node.codec.serializersModule,
            )
            recordConsumed(node.store, rawBytes, fileVersion, backupRequested)
            ResolvedNode(
                value = result.value,
                needsWrite = true,
                migrated = true,
                fromVersion = fileVersion,
                steps = result.executedSteps,
                sourceStoreIds = setOf(node.store.id),
            )
        }

        else -> resolveDowngrade(node, versioning, rawBytes, document, fileVersion, isActiveRoot, backupRequested)
    }

    private fun <T> resolveDowngrade(
        node: ConfigNodeSpec<T>,
        versioning: ResolvedVersioning,
        rawBytes: ByteArray,
        document: JsonObject,
        fileVersion: Int,
        isActiveRoot: Boolean,
        backupRequested: Boolean,
    ): ResolvedNode<T> {
        if (!isActiveRoot || node !is ConfigSpec<T>) {
            throw ConfigDowngradeException(fileVersion, versioning.targetVersion)
        }
        return when (node.downgradePolicy) {
            DowngradePolicy.FAIL -> throw ConfigDowngradeException(fileVersion, versioning.targetVersion)

            DowngradePolicy.LOAD_LENIENT -> {
                val cleaned = LinkedHashMap(document).apply {
                    remove(versioning.versionField)
                }
                val decoded = internalDocumentJson(node.codec.serializersModule)
                    .decodeFromJsonElement(node.serializer, JsonObject(cleaned))
                ResolvedNode(
                    value = decoded,
                    needsWrite = false,
                    migrated = false,
                    fromVersion = fileVersion,
                    steps = emptyList(),
                    sourceStoreIds = emptySet(),
                )
            }

            DowngradePolicy.BACKUP_AND_RESET -> {
                recordConsumed(node.store, rawBytes, fileVersion, backupRequested)
                ResolvedNode(
                    value = node.default(),
                    needsWrite = true,
                    migrated = false,
                    fromVersion = fileVersion,
                    steps = emptyList(),
                    sourceStoreIds = setOf(node.store.id),
                )
            }
        }
    }

    private fun <T> resolveFromAncestry(
        node: ConfigNodeSpec<T>,
        backupRequested: Boolean,
    ): ResolvedNode<T>? {
        val ancestry = node.ancestry ?: return null
        val entries = ancestry.ancestors.map { ancestor ->
            ancestor to resolveNode(ancestor, isActiveRoot = false, backupRequested = backupRequested)
        }
        val present = entries.mapNotNull { (ancestor, resolved) -> resolved?.let { ancestor to it } }
        if (present.isEmpty()) return null

        val fromVersion = present.minOf { (_, resolved) -> resolved.fromVersion }
        val stepFrom = present.minOf { (ancestor, _) -> ancestor.effectiveVersion }
        val transformed = try {
            ancestry.transform(entries.map { (_, resolved) -> resolved?.value })
        } catch (error: Throwable) {
            throw ConfigMigrationStepException(stepFrom, node.effectiveVersion, error)
        }

        return ResolvedNode(
            value = transformed,
            needsWrite = true,
            migrated = true,
            fromVersion = fromVersion,
            steps = present.flatMap { (_, resolved) -> resolved.steps } + (stepFrom to node.effectiveVersion),
            sourceStoreIds = present.flatMapTo(linkedSetOf()) { (_, resolved) -> resolved.sourceStoreIds },
        )
    }

    private fun <T> buildUnchangedResult(
        node: ConfigNodeSpec<T>,
        value: T,
        rawBytes: ByteArray,
        fileVersion: Int,
        isActiveRoot: Boolean,
        backupRequested: Boolean,
    ): ResolvedNode<T> {
        val sourceIds = if (!isActiveRoot) {
            recordConsumed(node.store, rawBytes, fileVersion, backupRequested)
            setOf(node.store.id)
        } else {
            emptySet()
        }
        return ResolvedNode(
            value = value,
            needsWrite = false,
            migrated = false,
            fromVersion = fileVersion,
            steps = emptyList(),
            sourceStoreIds = sourceIds,
        )
    }

    private fun recordConsumed(
        store: ConfigStore,
        rawBytes: ByteArray,
        fileVersion: Int,
        backupRequested: Boolean,
    ) {
        val existing = consumedSources[store.id]
        if (existing != null) {
            existing.shouldBackup = existing.shouldBackup || backupRequested
        } else {
            consumedSources[store.id] = ConsumedSource(
                store = store,
                rawBytes = rawBytes,
                fileVersion = fileVersion,
                shouldBackup = backupRequested,
            )
        }
    }
}
