package dev.pandasystems.pandalib.config.handle

import dev.pandasystems.pandalib.config.ConfigEngine
import dev.pandasystems.pandalib.config.ConfigSpec
import dev.pandasystems.pandalib.config.activeSerializerFor
import dev.pandasystems.pandalib.config.codecs.EncodeOptions
import dev.pandasystems.pandalib.config.codecs.SchemaPlacement
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.schema.JsonSchemaGenerator
import kotlinx.serialization.KSerializer

internal class DefaultConfigHandle<T>(
    private val spec: ConfigSpec<T>,
    initialValue: T,
) : ConfigHandle<T> {
    private var currentValue: T = initialValue

    private val activeSerializer: KSerializer<T> = activeSerializerFor(spec.serializer, spec.versioning)

    override val value: T
        get() = currentValue

    override val version: Int?
        get() = spec.version

    override val schemaReference: String? = when (val schema = spec.schema) {
        ConfigSchema.Disabled -> null
        is ConfigSchema.Local -> spec.store.resolveSchemaReference(schema.directory, schema.fileName)
        is ConfigSchema.Remote -> schema.uri
    }

    private val schemaActive: Boolean = schemaReference != null

    private val encodeOptions: EncodeOptions = EncodeOptions(
        inlineComments = spec.comments.emitInlineComments(schemaActive),
        schemaReference = schemaReference.takeIf { spec.codec.schemaPlacement != SchemaPlacement.NONE },
    )

    override fun reload(): T {
        currentValue = ConfigEngine.reloadSingle(spec)
        return currentValue
    }

    override fun save() {
        syncLocalSchema()
        persistCurrent()
    }

    override fun update(transform: (T) -> T): T {
        currentValue = transform(currentValue)
        return currentValue
    }

    internal fun setCurrentValue(value: T) {
        currentValue = value
    }

    internal fun persistCurrent() {
        spec.store.writeAtomically(spec.codec.encode(activeSerializer, currentValue, encodeOptions))
    }

    internal fun syncLocalSchema() {
        val local = spec.schema as? ConfigSchema.Local ?: return
        val bytes = JsonSchemaGenerator.generate(
            serializer = spec.serializer,
            defaultValue = spec.default(),
            serializersModule = spec.codec.serializersModule,
            includeDescriptions = spec.comments.emitSchemaDescriptions(schemaActive),
            includeSchemaProperty = spec.codec.schemaPlacement == SchemaPlacement.PROPERTY && schemaReference != null,
            versionField = spec.versioning?.versionField,
            targetVersion = spec.versioning?.targetVersion,
            versionComment = spec.versioning?.versionComment,
            title = local.title,
        )
        spec.store.writeSchema(local.directory, local.fileName, bytes)
    }
}
