package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.document.ConfigLong
import dev.pandasystems.pandalib.config.document.ConfigNull
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigRawScalar
import dev.pandasystems.pandalib.config.document.decodeConfigNode
import dev.pandasystems.pandalib.config.document.encodeConfigNode
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.CompositeDecoder

internal data class ResolvedVersioning(
    val targetVersion: Int,
    val versionField: String,
    val versionComment: String,
    val migrations: ConfigMigrations?,
)

internal data class MigrationExecutionResult<T>(
    val value: T,
    val executedSteps: List<Pair<Int, Int>>,
    val shouldBackup: Boolean,
)

@OptIn(ExperimentalSerializationApi::class)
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
        migrations?.targetVersion?.let { "migrations.targetVersion=$it" to it },
    )
    require(versionSources.isNotEmpty()) {
        "Config migrations were supplied without a target version; annotate the config with @ConfigVersion(...) " +
            "or pass version/targetVersion"
    }

    val distinctVersions = versionSources.map { it.second }.distinct()
    require(distinctVersions.size == 1) {
        "Conflicting config versions specified: ${versionSources.joinToString { it.first }}"
    }

    val targetVersion = distinctVersions.single()
    require(targetVersion >= 0) { "Config version must be >= 0, was $targetVersion" }

    val versionField = resolveVersionField(annotation, migrations)
    val versionComment = resolveVersionComment(annotation, migrations)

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

internal fun extractVersion(document: ConfigObject, versionField: String): Int {
    val node = document[versionField] ?: return 0
    return when (node) {
        ConfigNull -> 0
        is ConfigLong -> {
            if (node.value !in 0L..Int.MAX_VALUE.toLong()) {
                throw InvalidConfigVersionException(
                    field = versionField,
                    rawValue = node.value,
                    message = "Config version in '$versionField' out of valid non-negative Int range: ${node.value}",
                )
            }
            node.value.toInt()
        }

        is ConfigRawScalar -> {
            val parsed = node.content.toIntOrNull()
            if (parsed == null || parsed < 0) {
                throw InvalidConfigVersionException(
                    field = versionField,
                    rawValue = node.content,
                    message = "Invalid config version '${node.content}' in '$versionField'",
                )
            }
            parsed
        }

        else -> throw InvalidConfigVersionException(
            field = versionField,
            rawValue = node,
            message = "Expected non-negative integer for '$versionField', found $node",
        )
    }
}

internal fun <T> executeMigrationPipeline(
    document: ConfigObject,
    fromVersion: Int,
    versioning: ResolvedVersioning,
    targetSerializer: KSerializer<T>,
): MigrationExecutionResult<T> {
    val migrations = versioning.migrations
    val steps = migrations?.resolvePath(fromVersion, versioning.targetVersion)
        ?: throw MissingMigrationPathException(fromVersion, versioning.targetVersion)

    val workingDoc = document.deepCopy()
    workingDoc.remove(versioning.versionField)

    val shouldBackup = steps.any { it.backup ?: migrations.backupByDefault }
    var directResult: T? = null
    var hasDirectResult = false

    steps.forEachIndexed { index, step ->
        val isLastStep = index == steps.lastIndex
        try {
            when (step) {
                is DocumentMigrationStep -> {
                    ConfigMigrationScope(workingDoc).apply(step.transform)
                }

                is TypedMigrationStep<*, *> -> {
                    val outcome = executeTypedStep(
                        step = step,
                        document = workingDoc,
                        targetSerializer = targetSerializer,
                        isLastStep = isLastStep,
                    )
                    if (outcome.usedDirectResult) {
                        @Suppress("UNCHECKED_CAST")
                        directResult = outcome.directValue as T
                        hasDirectResult = true
                    } else {
                        workingDoc.entries.clear()
                        workingDoc.entries.putAll(outcome.encodedObject!!.entries)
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
        decodeConfigNode(targetSerializer, workingDoc)
    }

    return MigrationExecutionResult(
        value = finalValue,
        executedSteps = steps.map { it.from to it.to },
        shouldBackup = shouldBackup,
    )
}

private data class TypedStepOutcome(
    val usedDirectResult: Boolean,
    val directValue: Any?,
    val encodedObject: ConfigObject?,
)

private fun <From, To, Target> executeTypedStep(
    step: TypedMigrationStep<From, To>,
    document: ConfigObject,
    targetSerializer: KSerializer<Target>,
    isLastStep: Boolean,
): TypedStepOutcome {
    val fromValue = decodeConfigNode(step.fromSerializer, document)
    val toValue = step.transform(fromValue)
    if (isLastStep && step.toSerializer === targetSerializer) {
        return TypedStepOutcome(usedDirectResult = true, directValue = toValue, encodedObject = null)
    }
    val encoded = encodeConfigNode(step.toSerializer, toValue)
    val encodedObj = encoded as? ConfigObject
        ?: error(
            "Typed migration ${step.from} -> ${step.to} output must serialize as an object, found $encoded",
        )
    return TypedStepOutcome(usedDirectResult = false, directValue = null, encodedObject = encodedObj)
}

private fun resolveVersionField(
    annotation: ConfigVersion?,
    migrations: ConfigMigrations?,
): String {
    val migrationField = migrations?.versionField
    val annotationField = annotation?.field
    if (migrationField != null &&
        annotationField != null &&
        annotationField != DEFAULT_CONFIG_VERSION_FIELD &&
        annotationField != migrationField
    ) {
        throw IllegalArgumentException(
            "Conflicting version field names: @ConfigVersion uses '$annotationField' " +
                "but migrations specifies '$migrationField'",
        )
    }
    return migrationField ?: annotationField ?: DEFAULT_CONFIG_VERSION_FIELD
}

private fun resolveVersionComment(
    annotation: ConfigVersion?,
    migrations: ConfigMigrations?,
): String {
    val migrationComment = migrations?.versionComment
    val annotationComment = annotation?.comment
    if (migrationComment != null &&
        annotationComment != null &&
        annotationComment != DEFAULT_CONFIG_VERSION_COMMENT &&
        annotationComment != migrationComment
    ) {
        throw IllegalArgumentException(
            "Conflicting version comments configured on @ConfigVersion and migrations",
        )
    }
    return migrationComment ?: annotationComment ?: DEFAULT_CONFIG_VERSION_COMMENT
}
