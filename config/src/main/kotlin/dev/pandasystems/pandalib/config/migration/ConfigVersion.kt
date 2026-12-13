package dev.pandasystems.pandalib.config.migration

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialInfo

const val DEFAULT_CONFIG_VERSION_FIELD: String = "configVersion"
const val DEFAULT_CONFIG_VERSION_COMMENT: String = "Config schema version. Do not change manually."

@OptIn(ExperimentalSerializationApi::class)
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
