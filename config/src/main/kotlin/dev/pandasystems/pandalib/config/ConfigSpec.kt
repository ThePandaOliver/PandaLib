package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.migration.*
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import java.util.*

internal sealed interface ConfigAncestry<T> {
    val ancestors: List<ConfigNodeSpec<*>>

    class Single<From, T>(
        val ancestor: ConfigNodeSpec<From>,
        val transform: (From) -> T,
    ) : ConfigAncestry<T> {
        override val ancestors: List<ConfigNodeSpec<*>> = listOf(ancestor)
    }

    class MergeTwo<A, B, T>(
        val first: ConfigNodeSpec<A>,
        val second: ConfigNodeSpec<B>,
        val transform: (A?, B?) -> T,
    ) : ConfigAncestry<T> {
        override val ancestors: List<ConfigNodeSpec<*>> = listOf(first, second)
    }

    class MergeThree<A, B, C, T>(
        val first: ConfigNodeSpec<A>,
        val second: ConfigNodeSpec<B>,
        val third: ConfigNodeSpec<C>,
        val transform: (A?, B?, C?) -> T,
    ) : ConfigAncestry<T> {
        override val ancestors: List<ConfigNodeSpec<*>> = listOf(first, second, third)
    }
}

sealed interface ConfigNodeSpec<T> {
    val store: ConfigStore
    val codec: ConfigCodec
    val serializer: KSerializer<T>
    val version: Int?
    val schema: ConfigSchema
}

internal val <T> ConfigNodeSpec<T>.versioning: ResolvedVersioning?
    get() = when (this) {
        is LegacyConfigSpec -> versioning
        is ConfigSpec -> versioning
    }

internal val <T> ConfigNodeSpec<T>.ancestry: ConfigAncestry<T>?
    get() = when (this) {
        is LegacyConfigSpec -> ancestry
        is ConfigSpec -> ancestry
    }

internal val <T> ConfigNodeSpec<T>.effectiveVersion: Int
    get() = versioning?.targetVersion ?: 0

class LegacyConfigSpec<T> internal constructor(
    override val store: ConfigStore,
    override val codec: ConfigCodec,
    override val serializer: KSerializer<T>,
    override val schema: ConfigSchema,
    internal val versioning: ResolvedVersioning?,
    internal val ancestry: ConfigAncestry<T>?,
) : ConfigNodeSpec<T> {
    override val version: Int?
        get() = versioning?.targetVersion

    init {
        validateSpecNode(this)
    }
}

class ConfigSpec<T> internal constructor(
    override val store: ConfigStore,
    val default: () -> T,
    override val codec: ConfigCodec,
    override val serializer: KSerializer<T>,
    override val schema: ConfigSchema,
    val comments: CommentMode,
    val backupBeforeMigrate: Boolean,
    val downgradePolicy: DowngradePolicy,
    val onMigrated: ((ConfigMigrationEvent) -> Unit)?,
    internal val versioning: ResolvedVersioning?,
    internal val ancestry: ConfigAncestry<T>?,
) : ConfigNodeSpec<T> {
    override val version: Int?
        get() = versioning?.targetVersion

    init {
        validateSpecNode(this)
    }
}

@ConfigMigrationDsl
open class LegacyConfigSpecBuilder<T> internal constructor() {
    internal val stepCollector = MigrationStepCollector()
    internal var ancestry: ConfigAncestry<T>? = null

    fun migrate(
        from: Int,
        to: Int,
        block: ConfigMigrationScope.() -> Unit,
    ) {
        stepCollector.add(from, to, block)
    }

    fun <From> from(
        ancestor: ConfigNodeSpec<From>,
        transform: (From) -> T,
    ) {
        require(ancestry == null) { "Only one ancestor or merge declaration can be registered per config spec" }
        ancestry = ConfigAncestry.Single(ancestor, transform)
    }

    fun from(ancestor: ConfigNodeSpec<T>) {
        from(ancestor) { it }
    }

    fun <A, B> merge(
        first: ConfigNodeSpec<A>,
        second: ConfigNodeSpec<B>,
        transform: (A?, B?) -> T,
    ) {
        require(ancestry == null) { "Only one ancestor or merge declaration can be registered per config spec" }
        ancestry = ConfigAncestry.MergeTwo(first, second, transform)
    }

    fun <A, B, C> merge(
        first: ConfigNodeSpec<A>,
        second: ConfigNodeSpec<B>,
        third: ConfigNodeSpec<C>,
        transform: (A?, B?, C?) -> T,
    ) {
        require(ancestry == null) { "Only one ancestor or merge declaration can be registered per config spec" }
        ancestry = ConfigAncestry.MergeThree(first, second, third, transform)
    }
}

@ConfigMigrationDsl
class ConfigSpecBuilder<T> internal constructor() : LegacyConfigSpecBuilder<T>() {
    var backupBeforeMigrate: Boolean = true
    var downgradePolicy: DowngradePolicy = DowngradePolicy.FAIL
    internal var onMigratedListener: ((ConfigMigrationEvent) -> Unit)? = null

    fun onMigrated(listener: (ConfigMigrationEvent) -> Unit) {
        onMigratedListener = listener
    }
}

inline fun <reified T> legacyConfigSpec(
    store: ConfigStore,
    codec: ConfigCodec = JsonConfigCodec(),
    serializer: KSerializer<T> = serializer(),
    version: Int? = null,
    schema: ConfigSchema = ConfigSchema.Local(),
    noinline block: LegacyConfigSpecBuilder<T>.() -> Unit = {},
): LegacyConfigSpec<T> = buildLegacyConfigSpec(store, codec, serializer, version, schema, block)

@PublishedApi
internal fun <T> buildLegacyConfigSpec(
    store: ConfigStore,
    codec: ConfigCodec,
    serializer: KSerializer<T>,
    version: Int?,
    schema: ConfigSchema,
    block: LegacyConfigSpecBuilder<T>.() -> Unit,
): LegacyConfigSpec<T> {
    val builder = LegacyConfigSpecBuilder<T>().apply(block)
    val versioning = resolveVersioning(serializer, version, builder.stepCollector.buildOrNull())
    return LegacyConfigSpec(
        store = store,
        codec = codec,
        serializer = serializer,
        schema = schema,
        versioning = versioning,
        ancestry = builder.ancestry,
    )
}

inline fun <reified T> configSpec(
    store: ConfigStore,
    noinline default: () -> T,
    codec: ConfigCodec = JsonConfigCodec(),
    serializer: KSerializer<T> = serializer(),
    version: Int? = null,
    schema: ConfigSchema = ConfigSchema.Local(),
    comments: CommentMode = CommentMode.AUTO,
    noinline block: ConfigSpecBuilder<T>.() -> Unit = {},
): ConfigSpec<T> = buildConfigSpec(store, default, codec, serializer, version, schema, comments, block)

@PublishedApi
internal fun <T> buildConfigSpec(
    store: ConfigStore,
    default: () -> T,
    codec: ConfigCodec,
    serializer: KSerializer<T>,
    version: Int?,
    schema: ConfigSchema,
    comments: CommentMode,
    block: ConfigSpecBuilder<T>.() -> Unit,
): ConfigSpec<T> {
    val builder = ConfigSpecBuilder<T>().apply(block)
    val versioning = resolveVersioning(serializer, version, builder.stepCollector.buildOrNull())
    return ConfigSpec(
        store = store,
        default = default,
        codec = codec,
        serializer = serializer,
        schema = schema,
        comments = comments,
        backupBeforeMigrate = builder.backupBeforeMigrate,
        downgradePolicy = builder.downgradePolicy,
        onMigrated = builder.onMigratedListener,
        versioning = versioning,
        ancestry = builder.ancestry,
    )
}

private fun validateSpecNode(node: ConfigNodeSpec<*>) {
    if (node.versioning != null && !node.codec.supportsDocumentParsing) {
        throw UnsupportedOperationException(
            "Config versioning and tree migrations require a codec with document parsing support, " +
                "got ${node.codec::class.qualifiedName}",
        )
    }

    val visiting = Collections.newSetFromMap(IdentityHashMap<ConfigNodeSpec<*>, Boolean>())
    val visited = Collections.newSetFromMap(IdentityHashMap<ConfigNodeSpec<*>, Boolean>())
    val properAncestors = mutableListOf<ConfigNodeSpec<*>>()

    fun walkAncestors(current: ConfigNodeSpec<*>, isRoot: Boolean) {
        if (!visiting.add(current)) {
            throw IllegalArgumentException("Cycle detected in config ancestry graph")
        }
        if (visited.add(current) && !isRoot) {
            properAncestors.add(current)
        }
        current.ancestry?.ancestors.orEmpty().forEach { parent ->
            walkAncestors(parent, isRoot = false)
        }
        visiting.remove(current)
    }

    walkAncestors(node, isRoot = true)

    for (ancestor in properAncestors) {
        if (ancestor.store.id == node.store.id) {
            require(node.versioning != null && node.effectiveVersion > ancestor.effectiveVersion) {
                "Same-store ancestor for '${node.store.id}' must have a strictly lower version " +
                    "(${ancestor.effectiveVersion}) than child (${node.effectiveVersion})"
            }
            if (!node.codec.supportsDocumentParsing || !ancestor.codec.supportsDocumentParsing) {
                throw UnsupportedOperationException(
                    "Same-store config ancestry requires codecs with document parsing support",
                )
            }
        }
    }
}

internal fun collectProperAncestors(root: ConfigNodeSpec<*>): List<ConfigNodeSpec<*>> {
    val visited = Collections.newSetFromMap(IdentityHashMap<ConfigNodeSpec<*>, Boolean>())
    val result = mutableListOf<ConfigNodeSpec<*>>()

    fun visit(current: ConfigNodeSpec<*>, isRoot: Boolean) {
        if (!visited.add(current)) return
        if (!isRoot) result.add(current)
        current.ancestry?.ancestors.orEmpty().forEach { visit(it, isRoot = false) }
    }

    visit(root, isRoot = true)
    return result
}
