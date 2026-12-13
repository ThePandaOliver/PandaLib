package dev.pandasystems.pandalib.config.handle

import dev.pandasystems.pandalib.config.codecs.*
import dev.pandasystems.pandalib.config.migration.*
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.schema.JsonSchemaGenerator
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

internal class DefaultConfigHandle<T>(
    private val store: ConfigStore,
    private val codec: ConfigCodec,
    private val serializer: KSerializer<T>,
    private val default: () -> T,
    private val versioning: ResolvedVersioning? = null,
    private val schema: ConfigSchema = ConfigSchema.Local(),
    private val comments: CommentMode = CommentMode.AUTO,
) : ConfigHandle<T> {
    private var currentValue: T = default()

    private val activeSerializer: KSerializer<T> = if (versioning != null) {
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

    override val value: T
        get() = currentValue

    override val version: Int?
        get() = versioning?.targetVersion

    override val schemaReference: String? = when (schema) {
        ConfigSchema.Disabled -> null
        is ConfigSchema.Local -> store.resolveSchemaReference(schema.directory, schema.fileName)
        is ConfigSchema.Remote -> schema.uri
    }

    private val schemaActive: Boolean = schemaReference != null

    private val encodeOptions: EncodeOptions = EncodeOptions(
        inlineComments = comments.emitInlineComments(schemaActive),
        schemaReference = schemaReference.takeIf { codec.schemaPlacement != SchemaPlacement.NONE },
    )

    override fun reload(): T {
        val loaded = if (versioning == null) {
            reloadUnversioned()
        } else {
            reloadVersioned(versioning)
        }
        syncLocalSchema()
        currentValue = loaded
        return currentValue
    }

    override fun save() {
        syncLocalSchema()
        store.writeAtomically(codec.encode(activeSerializer, currentValue, encodeOptions))
    }

    override fun update(transform: (T) -> T): T {
        currentValue = transform(currentValue)
        return currentValue
    }

    private fun reloadUnversioned(): T = if (store.exists()) {
        codec.decode(serializer, store.read())
    } else {
        default().also { created ->
            store.writeAtomically(codec.encode(serializer, created, encodeOptions))
        }
    }

    private fun reloadVersioned(versioning: ResolvedVersioning): T {
        if (!store.exists()) {
            return default().also { created ->
                store.writeAtomically(codec.encode(activeSerializer, created, encodeOptions))
            }
        }

        val rawBytes = store.read()
        val document = codec.parseDocument(rawBytes)
        val fileVersion = extractVersion(document, versioning.versionField)

        return when {
            fileVersion == versioning.targetVersion -> {
                codec.decode(activeSerializer, rawBytes)
            }

            fileVersion < versioning.targetVersion -> {
                val shouldBackup = versioning.migrations?.backupBeforeMigrate != false
                val result = executeMigrationPipeline(
                    document = document,
                    fromVersion = fileVersion,
                    versioning = versioning,
                    targetSerializer = serializer,
                    serializersModule = codec.serializersModule,
                )
                if (shouldBackup) {
                    store.backup("v$fileVersion", rawBytes)
                }
                store.writeAtomically(codec.encode(activeSerializer, result.value, encodeOptions))
                versioning.migrations?.onMigrated?.invoke(
                    ConfigMigrationEvent(
                        fromVersion = fileVersion,
                        toVersion = versioning.targetVersion,
                        executedSteps = result.executedSteps,
                        backedUp = shouldBackup,
                    ),
                )
                result.value
            }

            else -> handleDowngrade(fileVersion, rawBytes, document, versioning)
        }
    }

    private fun handleDowngrade(
        fileVersion: Int,
        rawBytes: ByteArray,
        document: JsonObject,
        versioning: ResolvedVersioning,
    ): T = when (versioning.migrations?.downgradePolicy ?: DowngradePolicy.FAIL) {
        DowngradePolicy.FAIL -> {
            throw ConfigDowngradeException(fileVersion, versioning.targetVersion)
        }

        DowngradePolicy.LOAD_LENIENT -> {
            val cleaned = LinkedHashMap(document).apply {
                remove(versioning.versionField)
                remove($$"$schema")
            }
            internalDocumentJson(codec.serializersModule)
                .decodeFromJsonElement(serializer, JsonObject(cleaned))
        }

        DowngradePolicy.BACKUP_AND_RESET -> {
            if (versioning.migrations?.backupBeforeMigrate != false) {
                store.backup("v$fileVersion", rawBytes)
            }
            default().also { created ->
                store.writeAtomically(codec.encode(activeSerializer, created, encodeOptions))
            }
        }
    }

    private fun syncLocalSchema() {
        if (schema !is ConfigSchema.Local) return
        val bytes = JsonSchemaGenerator.generate(
            serializer = serializer,
            defaultValue = default(),
            serializersModule = codec.serializersModule,
            includeDescriptions = comments.emitSchemaDescriptions(schemaActive),
            includeSchemaProperty = codec.schemaPlacement == SchemaPlacement.PROPERTY && schemaReference != null,
            versionField = versioning?.versionField,
            targetVersion = versioning?.targetVersion,
            versionComment = versioning?.versionComment,
            title = schema.title,
        )
        store.writeSchema(schema.directory, schema.fileName, bytes)
    }
}
