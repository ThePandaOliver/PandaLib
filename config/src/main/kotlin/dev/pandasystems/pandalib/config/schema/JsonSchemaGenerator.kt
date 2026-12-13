package dev.pandasystems.pandalib.config.schema

import dev.pandasystems.pandalib.config.codecs.ConfigComment
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.json.*
import kotlinx.serialization.modules.SerializersModule

internal object JsonSchemaGenerator {
    private const val DRAFT_07 = "http://json-schema.org/draft-07/schema#"

    private val prettySchemaJson = Json { prettyPrint = true }

    fun <T> generate(
        serializer: SerializationStrategy<T>,
        defaultValue: T,
        serializersModule: SerializersModule,
        includeDescriptions: Boolean,
        includeSchemaProperty: Boolean,
        versionField: String?,
        targetVersion: Int?,
        versionComment: String?,
        title: String?,
    ): ByteArray {
        val defaultJson = Json {
            encodeDefaults = true
            explicitNulls = true
            this.serializersModule = serializersModule
        }
        val defaultElement: JsonElement? = try {
            defaultJson.encodeToJsonElement(serializer, defaultValue)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        val context = SchemaContext(includeDescriptions)
        val rootSchema = context.buildRootSchema(
            descriptor = serializer.descriptor,
            defaultElement = defaultElement,
            includeSchemaProperty = includeSchemaProperty,
            versionField = versionField,
            targetVersion = targetVersion,
            versionComment = versionComment,
            title = title,
        )
        return prettySchemaJson.encodeToString(JsonObject.serializer(), rootSchema).encodeToByteArray()
    }

    @OptIn(ExperimentalSerializationApi::class)
    private class SchemaContext(
        private val includeDescriptions: Boolean,
    ) {
        private val activeClasses = linkedSetOf<String>()
        private val referencedDefinitions = linkedSetOf<String>()
        private val definitions = linkedMapOf<String, JsonObject>()

        fun buildRootSchema(
            descriptor: SerialDescriptor,
            defaultElement: JsonElement?,
            includeSchemaProperty: Boolean,
            versionField: String?,
            targetVersion: Int?,
            versionComment: String?,
            title: String?,
        ): JsonObject {
            val rawName = descriptor.serialName.removeSuffix("?")
            val resolvedTitle = title ?: rawName.substringAfterLast('.')
            val baseSchema = if (descriptor.kind == StructureKind.CLASS) {
                buildClassObjectSchema(
                    descriptor = descriptor,
                    defaultObj = defaultElement as? JsonObject,
                    isRoot = true,
                    includeSchemaProperty = includeSchemaProperty,
                    versionField = versionField,
                    targetVersion = targetVersion,
                    versionComment = versionComment,
                )
            } else {
                buildSchema(descriptor, defaultElement, propAnnotations = emptyList())
            }

            return buildJsonObject {
                put($$"$schema", DRAFT_07)
                if (resolvedTitle.isNotBlank()) {
                    put("title", resolvedTitle)
                }
                if (includeDescriptions) {
                    descriptor.annotations.extractComment()?.let { desc ->
                        if ("description" !in baseSchema) {
                            put("description", desc)
                        }
                    }
                }
                baseSchema.forEach { (key, value) -> put(key, value) }
                if (definitions.isNotEmpty()) {
                    putJsonObject("definitions") {
                        definitions.forEach { (defName, defSchema) ->
                            put(defName, defSchema)
                        }
                    }
                }
            }
        }

        private fun buildSchema(
            descriptor: SerialDescriptor,
            defaultElement: JsonElement?,
            propAnnotations: List<Annotation>,
        ): JsonObject {
            val baseTypeSchema = buildTypeSchema(descriptor, defaultElement)
            val nullableSchema = if (descriptor.isNullable) {
                applyNullability(baseTypeSchema)
            } else {
                baseTypeSchema
            }

            val description = if (includeDescriptions) {
                propAnnotations.extractComment() ?: descriptor.annotations.extractComment()
            } else {
                null
            }

            val usableDefault = defaultElement?.takeIf {
                it !is JsonNull || descriptor.isNullable
            }

            if (description == null && usableDefault == null) {
                return nullableSchema
            }

            return buildJsonObject {
                nullableSchema.forEach { (key, value) -> put(key, value) }
                if (description != null && "description" !in nullableSchema) {
                    put("description", description)
                }
                if (usableDefault != null && "default" !in nullableSchema) {
                    put("default", usableDefault)
                }
            }
        }

        private fun buildTypeSchema(
            descriptor: SerialDescriptor,
            defaultElement: JsonElement?,
        ): JsonObject {
            val rawName = descriptor.serialName.removeSuffix("?")
            if (descriptor.isInline) {
                return when (rawName) {
                    "kotlin.UByte" -> integerSchema(0L, 255L)
                    "kotlin.UShort" -> integerSchema(0L, 65535L)
                    "kotlin.UInt" -> integerSchema(0L, 4294967295L)
                    "kotlin.ULong" -> buildJsonObject {
                        put("type", "integer")
                        put("minimum", 0)
                        put("maximum", JsonUnquotedLiteral("18446744073709551615"))
                    }
                    else -> {
                        val inner = descriptor.getElementDescriptor(0)
                        val innerSchema = buildTypeSchema(inner, defaultElement)
                        if (inner.isNullable) applyNullability(innerSchema) else innerSchema
                    }
                }
            }

            return when (descriptor.kind) {
                PrimitiveKind.BOOLEAN -> buildJsonObject { put("type", "boolean") }
                PrimitiveKind.BYTE -> integerSchema(Byte.MIN_VALUE.toLong(), Byte.MAX_VALUE.toLong())
                PrimitiveKind.SHORT -> integerSchema(Short.MIN_VALUE.toLong(), Short.MAX_VALUE.toLong())
                PrimitiveKind.INT -> integerSchema(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                PrimitiveKind.LONG -> buildJsonObject { put("type", "integer") }
                PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> buildJsonObject { put("type", "number") }
                PrimitiveKind.CHAR -> buildJsonObject {
                    put("type", "string")
                    put("minLength", 1)
                    put("maxLength", 1)
                }
                PrimitiveKind.STRING -> buildJsonObject { put("type", "string") }

                SerialKind.ENUM -> buildJsonObject {
                    put("type", "string")
                    putJsonArray("enum") {
                        for (index in 0 until descriptor.elementsCount) {
                            add(JsonPrimitive(descriptor.getElementName(index)))
                        }
                    }
                }

                StructureKind.LIST -> buildJsonObject {
                    put("type", "array")
                    val elementDesc = descriptor.getElementDescriptor(0)
                    put("items", buildSchema(elementDesc, defaultElement = null, propAnnotations = emptyList()))
                    if (rawName == "kotlin.collections.LinkedHashSet" || rawName == "kotlin.collections.HashSet") {
                        put("uniqueItems", true)
                    }
                }

                StructureKind.MAP -> buildJsonObject {
                    put("type", "object")
                    val keyDesc = descriptor.getElementDescriptor(0)
                    val valueDesc = descriptor.getElementDescriptor(1)
                    if (keyDesc.kind == SerialKind.ENUM) {
                        putJsonObject("propertyNames") {
                            putJsonArray("enum") {
                                for (index in 0 until keyDesc.elementsCount) {
                                    add(JsonPrimitive(keyDesc.getElementName(index)))
                                }
                            }
                        }
                    }
                    put("additionalProperties", buildSchema(valueDesc, defaultElement = null, propAnnotations = emptyList()))
                }

                StructureKind.CLASS -> buildClassReferenceOrInline(descriptor, defaultElement as? JsonObject)

                StructureKind.OBJECT -> buildJsonObject {
                    put("type", "object")
                    put("additionalProperties", false)
                }

                is PolymorphicKind, SerialKind.CONTEXTUAL -> buildJsonObject {}
            }
        }

        private fun buildClassReferenceOrInline(
            descriptor: SerialDescriptor,
            defaultObj: JsonObject?,
        ): JsonObject {
            val rawName = descriptor.serialName.removeSuffix("?")
            val defName = definitionName(rawName)
            if (rawName in activeClasses) {
                referencedDefinitions.add(rawName)
                return buildJsonObject {
                    put($$"$ref", "#/definitions/$defName")
                }
            }

            val classSchema = buildClassObjectSchema(
                descriptor = descriptor,
                defaultObj = defaultObj,
                isRoot = false,
                includeSchemaProperty = false,
                versionField = null,
                targetVersion = null,
                versionComment = null,
            )

            if (rawName in referencedDefinitions) {
                if (defName !in definitions) {
                    definitions[defName] = if (defaultObj == null) {
                        classSchema
                    } else {
                        buildClassObjectSchema(
                            descriptor = descriptor,
                            defaultObj = null,
                            isRoot = false,
                            includeSchemaProperty = false,
                            versionField = null,
                            targetVersion = null,
                            versionComment = null,
                        )
                    }
                }
                return buildJsonObject {
                    put($$"$ref", "#/definitions/$defName")
                }
            }
            return classSchema
        }

        private fun buildClassObjectSchema(
            descriptor: SerialDescriptor,
            defaultObj: JsonObject?,
            isRoot: Boolean,
            includeSchemaProperty: Boolean,
            versionField: String?,
            targetVersion: Int?,
            versionComment: String?,
        ): JsonObject {
            val rawName = descriptor.serialName.removeSuffix("?")
            activeClasses.add(rawName)
            try {
                val elementNames = (0 until descriptor.elementsCount).map { descriptor.getElementName(it) }
                val requiredFields = mutableListOf<String>()
                val properties = linkedMapOf<String, JsonObject>()

                if (isRoot && includeSchemaProperty && $$"$schema" !in elementNames) {
                    properties[$$"$schema"] = buildJsonObject {
                        put("type", "string")
                        if (includeDescriptions) {
                            put("description", "JSON Schema reference for editor validation and hover documentation.")
                        }
                    }
                }

                if (isRoot && versionField != null && targetVersion != null && versionField !in elementNames) {
                    properties[versionField] = buildJsonObject {
                        put("type", "integer")
                        put("const", targetVersion)
                        put("default", targetVersion)
                        if (includeDescriptions && !versionComment.isNullOrBlank()) {
                            put("description", versionComment)
                        }
                    }
                }

                for (index in 0 until descriptor.elementsCount) {
                    val propName = descriptor.getElementName(index)
                    val propDesc = descriptor.getElementDescriptor(index)
                    val propAnnotations = descriptor.getElementAnnotations(index)
                    val propDefault = defaultObj?.get(propName)
                    if (!descriptor.isElementOptional(index)) {
                        requiredFields.add(propName)
                    }
                    properties[propName] = buildSchema(propDesc, propDefault, propAnnotations)
                }

                val built = buildJsonObject {
                    put("type", "object")
                    putJsonObject("properties") {
                        properties.forEach { (key, propSchema) ->
                            put(key, propSchema)
                        }
                    }
                    if (requiredFields.isNotEmpty()) {
                        putJsonArray("required") {
                            requiredFields.forEach { add(JsonPrimitive(it)) }
                        }
                    }
                    put("additionalProperties", false)
                }

                if (isRoot && rawName in referencedDefinitions) {
                    val cleanDef = buildClassObjectSchema(
                        descriptor = descriptor,
                        defaultObj = null,
                        isRoot = false,
                        includeSchemaProperty = false,
                        versionField = null,
                        targetVersion = null,
                        versionComment = null,
                    )
                    definitions.putIfAbsent(definitionName(rawName), cleanDef)
                }

                return built
            } finally {
                activeClasses.remove(rawName)
            }
        }

        private fun applyNullability(schema: JsonObject): JsonObject {
            if ($$"$ref" in schema || "anyOf" in schema || "oneOf" in schema || "allOf" in schema) {
                return buildJsonObject {
                    putJsonArray("anyOf") {
                        add(schema)
                        add(buildJsonObject { put("type", "null") })
                    }
                }
            }
            val typeElement = schema["type"] as? JsonPrimitive ?: return schema
            return buildJsonObject {
                schema.forEach { (key, value) ->
                    when (key) {
                        "type" -> put("type", buildJsonArray {
                            add(typeElement)
                            add(JsonPrimitive("null"))
                        })
                        "enum" -> {
                            val existing = (value as? JsonArray).orEmpty()
                            put("enum", buildJsonArray {
                                existing.forEach(::add)
                                if (JsonNull !in existing) add(JsonNull)
                            })
                        }
                        else -> put(key, value)
                    }
                }
            }
        }

        private fun integerSchema(min: Long, max: Long): JsonObject = buildJsonObject {
            put("type", "integer")
            put("minimum", min)
            put("maximum", max)
        }

        private fun definitionName(rawSerialName: String): String =
            rawSerialName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }
}

private fun List<Annotation>.extractComment(): String? =
    filterIsInstance<ConfigComment>()
        .singleOrNull()
        ?.lines
        ?.joinToString("\n")
        ?.takeIf { it.isNotBlank() }
