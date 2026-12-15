package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.migration.*
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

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
        setAncestry(listOf(ancestor)) { values ->
            @Suppress("UNCHECKED_CAST")
            transform(values[0] as From)
        }
    }

    fun from(ancestor: ConfigNodeSpec<T>) {
        from(ancestor) { it }
    }

    fun <A, B> merge(
        first: ConfigNodeSpec<A>,
        second: ConfigNodeSpec<B>,
        transform: (A?, B?) -> T,
    ) {
        setAncestry(listOf(first, second)) { values ->
            @Suppress("UNCHECKED_CAST")
            transform(values[0] as A?, values[1] as B?)
        }
    }

    fun <A, B, C> merge(
        first: ConfigNodeSpec<A>,
        second: ConfigNodeSpec<B>,
        third: ConfigNodeSpec<C>,
        transform: (A?, B?, C?) -> T,
    ) {
        setAncestry(listOf(first, second, third)) { values ->
            @Suppress("UNCHECKED_CAST")
            transform(values[0] as A?, values[1] as B?, values[2] as C?)
        }
    }

    private fun setAncestry(
        ancestors: List<ConfigNodeSpec<*>>,
        transform: (List<Any?>) -> T,
    ) {
        require(ancestry == null) { "Only one ancestor or merge declaration can be registered per config spec" }
        ancestry = ConfigAncestry(ancestors, transform)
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
    noinline block: LegacyConfigSpecBuilder<T>.() -> Unit = {},
): LegacyConfigSpec<T> = buildLegacyConfigSpec(store, codec, serializer, version, block)

@PublishedApi
internal fun <T> buildLegacyConfigSpec(
    store: ConfigStore,
    codec: ConfigCodec,
    serializer: KSerializer<T>,
    version: Int?,
    block: LegacyConfigSpecBuilder<T>.() -> Unit,
): LegacyConfigSpec<T> {
    val builder = LegacyConfigSpecBuilder<T>().apply(block)
    val versioning = resolveVersioning(serializer, version, builder.stepCollector.buildOrNull())
    return LegacyConfigSpec(
        store = store,
        codec = codec,
        serializer = serializer,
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
    noinline block: ConfigSpecBuilder<T>.() -> Unit = {},
): ConfigSpec<T> = buildConfigSpec(store, default, codec, serializer, version, block)

@PublishedApi
internal fun <T> buildConfigSpec(
    store: ConfigStore,
    default: () -> T,
    codec: ConfigCodec,
    serializer: KSerializer<T>,
    version: Int?,
    block: ConfigSpecBuilder<T>.() -> Unit,
): ConfigSpec<T> {
    val builder = ConfigSpecBuilder<T>().apply(block)
    val versioning = resolveVersioning(serializer, version, builder.stepCollector.buildOrNull())
    return ConfigSpec(
        store = store,
        default = default,
        codec = codec,
        serializer = serializer,
        backupBeforeMigrate = builder.backupBeforeMigrate,
        downgradePolicy = builder.downgradePolicy,
        onMigrated = builder.onMigratedListener,
        versioning = versioning,
        ancestry = builder.ancestry,
    )
}
