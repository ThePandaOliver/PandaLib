package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.codecs.internalDocumentJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.modules.SerializersModule

internal data class ResolvedVersioning(
    val targetVersion: Int,
    val versionField: String,
    val versionComment: String,
    val migrations: ConfigMigrations?,
)

internal data class MigrationExecutionResult<T>(
    val value: T,
    val executedSteps: List<Pair<Int, Int>>,
)

internal fun <T> resolveVersioning(
    serializer: KSerializer<T>,
    explicitVersion: Int?,
    migrations: ConfigMigrations?,
): ResolvedVersioning? {
    val annotation = serializer.descriptor.annotations
        .filterIsInstance<ConfigVersion>()
        .singleOrNull()

    if (annotation == null && explicitVersion == null && migrations == null) {
        return null
    }

    val versionSources = listOfNotNull(
        annotation?.let { "@ConfigVersion(${it.value})" to it.value },
        explicitVersion?.let { "version=$it" to it },
    )
    require(versionSources.isNotEmpty()) {
        "Config migrations were supplied without a target version; annotate the config with @ConfigVersion(...) " +
            "or pass version=..."
    }

    val distinctVersions = versionSources.map { it.second }.distinct()
    require(distinctVersions.size == 1) {
        "Conflicting config versions specified: ${versionSources.joinToString { it.first }}"
    }

    val targetVersion = distinctVersions.single()
    require(targetVersion >= 0) { "Config version must be >= 0, was $targetVersion" }

    val versionField = annotation?.field ?: DEFAULT_CONFIG_VERSION_FIELD
    val versionComment = annotation?.comment ?: DEFAULT_CONFIG_VERSION_COMMENT

    require(versionField.isNotBlank()) { "Config version field name must not be blank" }
    require(serializer.descriptor.kind == StructureKind.CLASS) {
        "Versioned configs must serialize as a class structure, found ${serializer.descriptor.kind}"
    }
    require(serializer.descriptor.getElementIndex(versionField) == CompositeDecoder.UNKNOWN_NAME) {
        "Config class ${serializer.descriptor.serialName} already declares property '$versionField'"
    }

    migrations?.validateForTarget(targetVersion)

    return ResolvedVersioning(
        targetVersion = targetVersion,
        versionField = versionField,
        versionComment = versionComment,
        migrations = migrations,
    )
}

internal fun extractVersion(document: JsonObject, versionField: String): Int {
    val node = document[versionField] ?: return 0
    if (node is JsonNull) return 0
    if (node is JsonPrimitive && !node.isString) {
        val parsed = node.content.toIntOrNull()
        if (parsed == null || parsed < 0) {
            throw InvalidConfigVersionException(
                field = versionField,
                rawValue = node.content,
                message = "Invalid config version '${node.content}' in '$versionField'",
            )
        }
        return parsed
    }
    throw InvalidConfigVersionException(
        field = versionField,
        rawValue = node,
        message = "Expected non-negative integer for '$versionField', found $node",
    )
}

internal fun <T> executeMigrationPipeline(
    document: JsonObject,
    fromVersion: Int,
    versioning: ResolvedVersioning,
    targetSerializer: KSerializer<T>,
    serializersModule: SerializersModule,
): MigrationExecutionResult<T> {
    val migrations = versioning.migrations
    val steps = migrations?.resolvePath(fromVersion, versioning.targetVersion)
        ?: throw MissingMigrationPathException(fromVersion, versioning.targetVersion)

    val initialMap = LinkedHashMap(document).apply {
        remove(versioning.versionField)
        remove("\$schema")
    }
    var workingDoc = JsonObject(initialMap)
    val docJson = internalDocumentJson(serializersModule)

    var directResult: T? = null
    var hasDirectResult = false

    steps.forEachIndexed { index, step ->
        val isLastStep = index == steps.lastIndex
        try {
            when (step) {
                is DocumentMigrationStep -> {
                    val scope = ConfigMigrationScope(workingDoc)
                    scope.apply(step.transform)
                    workingDoc = scope.root
                }

                is TypedMigrationStep<*, *> -> {
                    val outcome = executeTypedStep(
                        step = step,
                        document = workingDoc,
                        targetSerializer = targetSerializer,
                        docJson = docJson,
                        isLastStep = isLastStep,
                    )
                    if (outcome.usedDirectResult) {
                        @Suppress("UNCHECKED_CAST")
                        directResult = outcome.directValue as T
                        hasDirectResult = true
                    } else {
                        workingDoc = outcome.encodedObject!!
                    }
                }
            }
        } catch (error: Throwable) {
            throw ConfigMigrationStepException(step.from, step.to, error)
        }
    }

    val finalValue = if (hasDirectResult) {
        @Suppress("UNCHECKED_CAST")
        directResult as T
    } else {
        docJson.decodeFromJsonElement(targetSerializer, workingDoc)
    }

    return MigrationExecutionResult(
        value = finalValue,
        executedSteps = steps.map { it.from to it.to },
    )
}

private data class TypedStepOutcome(
    val usedDirectResult: Boolean,
    val directValue: Any?,
    val encodedObject: JsonObject?,
)

private fun <From, To, Target> executeTypedStep(
    step: TypedMigrationStep<From, To>,
    document: JsonObject,
    targetSerializer: KSerializer<Target>,
    docJson: kotlinx.serialization.json.Json,
    isLastStep: Boolean,
): TypedStepOutcome {
    val fromValue = docJson.decodeFromJsonElement(step.fromSerializer, document)
    val toValue = step.transform(fromValue)
    if (isLastStep && step.toSerializer === targetSerializer) {
        return TypedStepOutcome(usedDirectResult = true, directValue = toValue, encodedObject = null)
    }
    val encoded = docJson.encodeToJsonElement(step.toSerializer, toValue)
    val encodedObj = encoded as? JsonObject
        ?: error("Typed migration ${step.from} -> ${step.to} output must serialize as an object, found $encoded")
    return TypedStepOutcome(usedDirectResult = false, directValue = null, encodedObject = encodedObj)
}
