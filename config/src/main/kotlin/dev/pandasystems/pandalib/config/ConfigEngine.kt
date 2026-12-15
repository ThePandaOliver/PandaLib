package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.*
import dev.pandasystems.pandalib.config.handle.ConfigHandle
import dev.pandasystems.pandalib.config.handle.DefaultConfigHandle
import dev.pandasystems.pandalib.config.migration.*
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import java.util.*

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

object ConfigEngine {
    inline fun <reified T> load(
        store: ConfigStore,
        noinline default: () -> T,
        codec: ConfigCodec = JsonConfigCodec(),
        serializer: KSerializer<T> = serializer(),
        version: Int? = null,
        schema: ConfigSchema = ConfigSchema.Local(),
        comments: CommentMode = CommentMode.AUTO,
        noinline block: ConfigSpecBuilder<T>.() -> Unit = {},
    ): ConfigHandle<T> = load(
        configSpec(
            store = store,
            default = default,
            codec = codec,
            serializer = serializer,
            version = version,
            schema = schema,
            comments = comments,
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
            handlesBySpec[spec] = createHandle(spec, resolved.getValue(spec).value)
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

    private fun <T> createHandle(spec: ConfigSpec<T>, value: Any?): DefaultConfigHandle<T> {
        @Suppress("UNCHECKED_CAST")
        return DefaultConfigHandle(spec = spec, initialValue = value as T)
    }

    private fun resolveAndCommit(specs: List<ConfigSpec<*>>): Map<ConfigSpec<*>, ResolvedNode<*>> {
        if (specs.isEmpty()) return emptyMap()

        // Phase 1: resolve everything in memory before modifying any files
        val session = ResolutionSession()
        val results = IdentityHashMap<ConfigSpec<*>, ResolvedNode<*>>()
        for (spec in specs) {
            val resolved = session.resolveActiveSpec(spec)
            results[spec] = resolved
        }

        // Phase 2: Backup -> Write targets & sync schemas -> Delete old files/schemas -> Fire events
        val activeStoreIds = specs.map { it.store.id }.toSet()
        val activeSchemaIds = specs.mapNotNull { spec ->
            (spec.schema as? ConfigSchema.Local)?.let { local ->
                spec.store.resolveSchemaId(local.directory, local.fileName)
            }
        }.toSet()

        for (consumed in session.consumedSources.values) {
            if (consumed.shouldBackup) {
                consumed.store.backup("v${consumed.fileVersion}", consumed.rawBytes)
            }
        }

        for (spec in specs) {
            val resolved = results.getValue(spec)
            val handle = createHandle(spec, resolved.value)
            if (resolved.needsWrite) {
                handle.persistCurrent()
            }
            handle.syncLocalSchema()
        }

        for (consumed in session.consumedSources.values) {
            if (consumed.store.id !in activeStoreIds) {
                consumed.store.delete()
                if (consumed.schema is ConfigSchema.Local) {
                    val schemaId = consumed.store.resolveSchemaId(consumed.schema.directory, consumed.schema.fileName)
                    if (schemaId == null || schemaId !in activeSchemaIds) {
                        val oldSchemaBytes = consumed.store.readSchema(consumed.schema.directory, consumed.schema.fileName)
                        if (oldSchemaBytes != null) {
                            if (consumed.shouldBackup) {
                                consumed.store.backupSchema(
                                    consumed.schema.directory,
                                    consumed.schema.fileName,
                                    "v${consumed.fileVersion}",
                                    oldSchemaBytes,
                                )
                            }
                            consumed.store.deleteSchema(consumed.schema.directory, consumed.schema.fileName)
                        }
                    }
                }
            }
        }

        for (spec in specs) {
            val resolved = results.getValue(spec)
            if (resolved.migrated) {
                val backedUp = resolved.sourceStoreIds.any { id -> session.consumedSources[id]?.shouldBackup == true }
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

        return results
    }

    private data class ConsumedSource(
        val store: ConfigStore,
        val rawBytes: ByteArray,
        val fileVersion: Int,
        val schema: ConfigSchema,
        var shouldBackup: Boolean,
    )

    private data class ResolvedNode<T>(
        val value: T,
        val needsWrite: Boolean,
        val migrated: Boolean,
        val fromVersion: Int,
        val steps: List<Pair<Int, Int>>,
        val sourceStoreIds: Set<String>,
    )

    private class ResolutionSession {
        private val resolvedCache = IdentityHashMap<ConfigNodeSpec<*>, ResolvedNode<*>?>()
        val consumedSources = LinkedHashMap<String, ConsumedSource>()

        fun <T> resolveActiveSpec(spec: ConfigSpec<T>): ResolvedNode<T> =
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
            val sameStoreAncestorMaxVersion = collectProperAncestors(node)
                .filter { it.store.id == node.store.id }
                .maxOfOrNull { it.effectiveVersion }

            if (node.store.exists()) {
                val rawBytes = node.store.read()
                val versioning = node.versioning

                if (sameStoreAncestorMaxVersion != null || versioning != null) {
                    val versionField = versioning?.versionField ?: DEFAULT_CONFIG_VERSION_FIELD
                    val document = node.codec.parseDocument(rawBytes)
                    val fileVersion = extractVersion(document, versionField)

                    if (sameStoreAncestorMaxVersion != null && fileVersion <= sameStoreAncestorMaxVersion) {
                        return resolveFromAncestry(node, backupRequested)
                    }

                    if (versioning == null) {
                        val decoded = node.codec.decode(node.serializer, rawBytes)
                        return buildDirectUnversionedResult(node, decoded, rawBytes, isActiveRoot, backupRequested)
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
                } else {
                    val decoded = node.codec.decode(node.serializer, rawBytes)
                    return buildDirectUnversionedResult(node, decoded, rawBytes, isActiveRoot, backupRequested)
                }
            }

            return resolveFromAncestry(node, backupRequested)
        }

        private fun <T> buildDirectUnversionedResult(
            node: ConfigNodeSpec<T>,
            value: T,
            rawBytes: ByteArray,
            isActiveRoot: Boolean,
            backupRequested: Boolean,
        ): ResolvedNode<T> {
            val sourceIds = if (!isActiveRoot) {
                recordConsumed(node.store, rawBytes, fileVersion = 0, node.schema, backupRequested)
                setOf(node.store.id)
            } else {
                emptySet()
            }
            return ResolvedNode(
                value = value,
                needsWrite = false,
                migrated = false,
                fromVersion = 0,
                steps = emptyList(),
                sourceStoreIds = sourceIds,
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
                val serializer = activeSerializerFor(node.serializer, versioning)
                val decoded = node.codec.decode(serializer, rawBytes)
                val sourceIds = if (!isActiveRoot) {
                    recordConsumed(node.store, rawBytes, fileVersion, node.schema, backupRequested)
                    setOf(node.store.id)
                } else {
                    emptySet()
                }
                ResolvedNode(
                    value = decoded,
                    needsWrite = false,
                    migrated = false,
                    fromVersion = fileVersion,
                    steps = emptyList(),
                    sourceStoreIds = sourceIds,
                )
            }

            fileVersion < versioning.targetVersion -> {
                val result = executeTreeMigrations(
                    document = document,
                    fromVersion = fileVersion,
                    versioning = versioning,
                    targetSerializer = node.serializer,
                    serializersModule = node.codec.serializersModule,
                )
                recordConsumed(node.store, rawBytes, fileVersion, node.schema, backupRequested)
                ResolvedNode(
                    value = result.value,
                    needsWrite = true,
                    migrated = true,
                    fromVersion = fileVersion,
                    steps = result.executedSteps,
                    sourceStoreIds = setOf(node.store.id),
                )
            }

            else -> {
                if (!isActiveRoot || node !is ConfigSpec<T>) {
                    throw ConfigDowngradeException(fileVersion, versioning.targetVersion)
                }
                when (node.downgradePolicy) {
                    DowngradePolicy.FAIL -> {
                        throw ConfigDowngradeException(fileVersion, versioning.targetVersion)
                    }

                    DowngradePolicy.LOAD_LENIENT -> {
                        val cleaned = LinkedHashMap(document).apply {
                            remove(versioning.versionField)
                            remove("\$schema")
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
                        recordConsumed(node.store, rawBytes, fileVersion, node.schema, backupRequested)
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
        }

        private fun <T> resolveFromAncestry(
            node: ConfigNodeSpec<T>,
            backupRequested: Boolean,
        ): ResolvedNode<T>? {
            val ancestry = node.ancestry ?: return null
            return when (ancestry) {
                is ConfigAncestry.Single<*, T> -> resolveSingleAncestor(node, ancestry, backupRequested)
                is ConfigAncestry.MergeTwo<*, *, T> -> resolveMergeTwo(node, ancestry, backupRequested)
                is ConfigAncestry.MergeThree<*, *, *, T> -> resolveMergeThree(node, ancestry, backupRequested)
            }
        }

        private fun <From, T> resolveSingleAncestor(
            node: ConfigNodeSpec<T>,
            ancestry: ConfigAncestry.Single<From, T>,
            backupRequested: Boolean,
        ): ResolvedNode<T>? {
            val resolved = resolveNode(ancestry.ancestor, isActiveRoot = false, backupRequested = backupRequested)
                ?: return null
            val transformed = try {
                ancestry.transform(resolved.value)
            } catch (error: Throwable) {
                throw ConfigMigrationStepException(ancestry.ancestor.effectiveVersion, node.effectiveVersion, error)
            }
            return ResolvedNode(
                value = transformed,
                needsWrite = true,
                migrated = true,
                fromVersion = resolved.fromVersion,
                steps = resolved.steps + (ancestry.ancestor.effectiveVersion to node.effectiveVersion),
                sourceStoreIds = resolved.sourceStoreIds,
            )
        }

        private fun <A, B, T> resolveMergeTwo(
            node: ConfigNodeSpec<T>,
            ancestry: ConfigAncestry.MergeTwo<A, B, T>,
            backupRequested: Boolean,
        ): ResolvedNode<T>? {
            val r1 = resolveNode(ancestry.first, isActiveRoot = false, backupRequested = backupRequested)
            val r2 = resolveNode(ancestry.second, isActiveRoot = false, backupRequested = backupRequested)
            return finishMerge(
                node = node,
                entries = listOf(ancestry.first to r1, ancestry.second to r2),
            ) {
                ancestry.transform(r1?.value, r2?.value)
            }
        }

        private fun <A, B, C, T> resolveMergeThree(
            node: ConfigNodeSpec<T>,
            ancestry: ConfigAncestry.MergeThree<A, B, C, T>,
            backupRequested: Boolean,
        ): ResolvedNode<T>? {
            val r1 = resolveNode(ancestry.first, isActiveRoot = false, backupRequested = backupRequested)
            val r2 = resolveNode(ancestry.second, isActiveRoot = false, backupRequested = backupRequested)
            val r3 = resolveNode(ancestry.third, isActiveRoot = false, backupRequested = backupRequested)
            return finishMerge(
                node = node,
                entries = listOf(ancestry.first to r1, ancestry.second to r2, ancestry.third to r3),
            ) {
                ancestry.transform(r1?.value, r2?.value, r3?.value)
            }
        }

        private inline fun <T> finishMerge(
            node: ConfigNodeSpec<T>,
            entries: List<Pair<ConfigNodeSpec<*>, ResolvedNode<*>?>>,
            crossinline transform: () -> T,
        ): ResolvedNode<T>? {
            val present = entries.mapNotNull { (spec, resolved) -> resolved?.let { spec to it } }
            if (present.isEmpty()) return null

            val fromVersion = present.minOf { (_, resolved) -> resolved.fromVersion }
            val mergeStepFrom = present.minOf { (spec, _) -> spec.effectiveVersion }
            val transformed = try {
                transform()
            } catch (error: Throwable) {
                throw ConfigMigrationStepException(mergeStepFrom, node.effectiveVersion, error)
            }
            val combinedSteps = present.flatMap { (_, resolved) -> resolved.steps } +
                (mergeStepFrom to node.effectiveVersion)
            val combinedSourceIds = present.flatMapTo(linkedSetOf()) { (_, resolved) -> resolved.sourceStoreIds }

            return ResolvedNode(
                value = transformed,
                needsWrite = true,
                migrated = true,
                fromVersion = fromVersion,
                steps = combinedSteps,
                sourceStoreIds = combinedSourceIds,
            )
        }

        private fun recordConsumed(
            store: ConfigStore,
            rawBytes: ByteArray,
            fileVersion: Int,
            schema: ConfigSchema,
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
                    schema = schema,
                    shouldBackup = backupRequested,
                )
            }
        }
    }
}

internal fun <T> activeSerializerFor(
    serializer: KSerializer<T>,
    versioning: ResolvedVersioning?,
): KSerializer<T> = if (versioning != null) {
    EnvelopeSerializer(
        kDelegate = serializer,
        headers = listOf(
            HeaderField.IntField(
                name = versioning.versionField,
                value = versioning.targetVersion,
                comment = versioning.versionComment,
            ),
        ),
    )
} else {
    serializer
}
