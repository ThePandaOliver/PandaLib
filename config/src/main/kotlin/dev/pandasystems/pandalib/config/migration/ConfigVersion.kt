package dev.pandasystems.pandalib.config.migration

import kotlinx.serialization.SerialInfo

const val DEFAULT_CONFIG_VERSION_FIELD: String = "configVersion"
const val DEFAULT_CONFIG_VERSION_COMMENT: String = "Config schema version. Do not change manually."

@SerialInfo
@Target(AnnotationTarget.CLASS)
annotation class ConfigVersion(
    val value: Int,
    val field: String = DEFAULT_CONFIG_VERSION_FIELD,
    val comment: String = DEFAULT_CONFIG_VERSION_COMMENT,
)

enum class DowngradePolicy {
    FAIL,
    LOAD_LENIENT,
    BACKUP_AND_RESET,
}

data class ConfigMigrationEvent(
    val fromVersion: Int,
    val toVersion: Int,
    val executedSteps: List<Pair<Int, Int>>,
    val backedUp: Boolean,
)

open class ConfigVersionException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

class InvalidConfigVersionException(
    val field: String,
    val rawValue: Any?,
    message: String,
) : ConfigVersionException(message)

class ConfigDowngradeException(
    val fileVersion: Int,
    val supportedVersion: Int,
) : ConfigVersionException(
    "Config file version $fileVersion is newer than supported version $supportedVersion",
)

class MissingMigrationPathException(
    val fromVersion: Int,
    val toVersion: Int,
) : ConfigVersionException(
    "No migration path found from version $fromVersion to version $toVersion",
)

class ConfigMigrationStepException(
    val fromVersion: Int,
    val toVersion: Int,
    cause: Throwable,
) : ConfigVersionException(
    "Config migration failed for step $fromVersion -> $toVersion: ${cause.message}",
    cause,
)
