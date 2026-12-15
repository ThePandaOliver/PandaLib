package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.engine.validateSpecNode
import dev.pandasystems.pandalib.config.migration.ConfigMigrationEvent
import dev.pandasystems.pandalib.config.migration.DowngradePolicy
import dev.pandasystems.pandalib.config.migration.ResolvedVersioning
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer

internal class ConfigAncestry<T>(
    val ancestors: List<ConfigNodeSpec<*>>,
    val transform: (List<Any?>) -> T,
)

sealed interface ConfigNodeSpec<T> {
    val store: ConfigStore
    val codec: ConfigCodec
    val serializer: KSerializer<T>
    val version: Int?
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
