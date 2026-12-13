package dev.pandasystems.pandalib.config.migration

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
