package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.handle.ConfigHandle
import dev.pandasystems.pandalib.config.handle.DefaultConfigHandle
import dev.pandasystems.pandalib.config.migration.ConfigMigrations
import dev.pandasystems.pandalib.config.migration.resolveVersioning
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

object ConfigManager {
    inline fun <reified T> load(
        store: ConfigStore,
        noinline default: () -> T,
        codec: ConfigCodec = JsonConfigCodec(),
        serializer: KSerializer<T> = serializer(),
        version: Int? = null,
        migrations: ConfigMigrations? = null,
        schema: ConfigSchema = ConfigSchema.Local(),
        comments: CommentMode = CommentMode.AUTO,
    ): ConfigHandle<T> = loadInternal(store, default, codec, serializer, version, migrations, schema, comments)

    @PublishedApi
    internal fun <T> loadInternal(
        store: ConfigStore,
        default: () -> T,
        codec: ConfigCodec,
        serializer: KSerializer<T>,
        version: Int? = null,
        migrations: ConfigMigrations? = null,
        schema: ConfigSchema = ConfigSchema.Local(),
        comments: CommentMode = CommentMode.AUTO,
    ): ConfigHandle<T> {
        val versioning = resolveVersioning(serializer, version, migrations)
        if (versioning != null && !codec.supportsDocumentParsing) {
            throw UnsupportedOperationException(
                "Config versioning and migrations require a codec with document parsing support, " +
                    "got ${codec::class.qualifiedName}",
            )
        }

        val handle = DefaultConfigHandle(
            store = store,
            codec = codec,
            serializer = serializer,
            default = default,
            versioning = versioning,
            schema = schema,
            comments = comments,
        )

        handle.reload()
        return handle
    }
}
