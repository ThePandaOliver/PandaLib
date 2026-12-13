package dev.pandasystems.pandalib.config.migration

import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

sealed interface ConfigMigrationStep {
    val from: Int
    val to: Int
    val backup: Boolean?
}

internal class DocumentMigrationStep(
    override val from: Int,
    override val to: Int,
    override val backup: Boolean?,
    val transform: ConfigMigrationScope.() -> Unit,
) : ConfigMigrationStep

internal class TypedMigrationStep<From, To>(
    override val from: Int,
    override val to: Int,
    override val backup: Boolean?,
    val fromSerializer: KSerializer<From>,
    val toSerializer: KSerializer<To>,
    val transform: (From) -> To,
) : ConfigMigrationStep

class ConfigMigrations internal constructor(
    val targetVersion: Int?,
    val versionField: String?,
    val versionComment: String?,
    val backupByDefault: Boolean,
    val downgradePolicy: DowngradePolicy,
    val steps: List<ConfigMigrationStep>,
    val onMigrated: ((ConfigMigrationEvent) -> Unit)?,
) {
    internal fun resolvePath(fromVersion: Int, toVersion: Int): List<ConfigMigrationStep>? {
        if (fromVersion == toVersion) return emptyList()
        if (fromVersion > toVersion) return null

        val outgoing = steps
            .groupBy { it.from }
            .mapValues { (_, list) -> list.sortedByDescending { it.to } }

        val queue = ArrayDeque<Int>()
        val visited = hashSetOf(fromVersion)
        val parentStep = hashMapOf<Int, ConfigMigrationStep>()

        queue.addLast(fromVersion)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (step in outgoing[current].orEmpty()) {
                if (step.to > toVersion || !visited.add(step.to)) {
                    continue
                }
                parentStep[step.to] = step
                if (step.to == toVersion) {
                    val path = mutableListOf<ConfigMigrationStep>()
                    var cursor = toVersion
                    while (cursor != fromVersion) {
                        val edge = parentStep.getValue(cursor)
                        path.add(edge)
                        cursor = edge.from
                    }
                    path.reverse()
                    return path
                }
                queue.addLast(step.to)
            }
        }

        return null
    }

    internal fun validateForTarget(targetVersion: Int) {
        require(targetVersion >= 0) { "Target config version must be >= 0, was $targetVersion" }
        for (step in steps) {
            require(step.to <= targetVersion) {
                "Migration step ${step.from} -> ${step.to} targets version ${step.to}, " +
                    "which exceeds target config version $targetVersion"
            }
            require(resolvePath(step.to, targetVersion) != null) {
                "Migration step ${step.from} -> ${step.to} cannot reach target config version $targetVersion"
            }
        }
    }
}

@ConfigMigrationDsl
class ConfigMigrationsBuilder(
    var targetVersion: Int? = null,
    var backupByDefault: Boolean = true,
) {
    var versionField: String? = null
    var versionComment: String? = null
    var downgradePolicy: DowngradePolicy = DowngradePolicy.FAIL

    private var onMigratedListener: ((ConfigMigrationEvent) -> Unit)? = null
    private val steps = mutableListOf<ConfigMigrationStep>()
    private val registeredTransitions = hashSetOf<Pair<Int, Int>>()

    fun onMigrated(listener: (ConfigMigrationEvent) -> Unit) {
        onMigratedListener = listener
    }

    fun migrate(
        from: Int,
        to: Int,
        backup: Boolean? = null,
        block: ConfigMigrationScope.() -> Unit,
    ) {
        registerTransition(from, to)
        steps.add(DocumentMigrationStep(from = from, to = to, backup = backup, transform = block))
    }

    inline fun <reified From, reified To> migrateTyped(
        from: Int,
        to: Int,
        backup: Boolean? = null,
        fromSerializer: KSerializer<From> = serializer(),
        toSerializer: KSerializer<To> = serializer(),
        noinline transform: (From) -> To,
    ) {
        addTypedStep(
            from = from,
            to = to,
            backup = backup,
            fromSerializer = fromSerializer,
            toSerializer = toSerializer,
            transform = transform,
        )
    }

    @PublishedApi
    internal fun <From, To> addTypedStep(
        from: Int,
        to: Int,
        backup: Boolean?,
        fromSerializer: KSerializer<From>,
        toSerializer: KSerializer<To>,
        transform: (From) -> To,
    ) {
        registerTransition(from, to)
        steps.add(
            TypedMigrationStep(
                from = from,
                to = to,
                backup = backup,
                fromSerializer = fromSerializer,
                toSerializer = toSerializer,
                transform = transform,
            ),
        )
    }

    fun build(): ConfigMigrations {
        versionField?.let { field ->
            require(field.isNotBlank()) { "Config version field name must not be blank" }
        }
        val migrations = ConfigMigrations(
            targetVersion = targetVersion,
            versionField = versionField,
            versionComment = versionComment,
            backupByDefault = backupByDefault,
            downgradePolicy = downgradePolicy,
            steps = steps.toList(),
            onMigrated = onMigratedListener,
        )
        targetVersion?.let(migrations::validateForTarget)
        return migrations
    }

    private fun registerTransition(from: Int, to: Int) {
        require(from >= 0) { "Migration source version must be >= 0, was $from" }
        require(to > from) { "Migration target version ($to) must be greater than source version ($from)" }
        val transition = from to to
        require(registeredTransitions.add(transition)) {
            "Duplicate migration step registered for $from -> $to"
        }
    }
}

fun configMigrations(
    targetVersion: Int? = null,
    backupByDefault: Boolean = true,
    block: ConfigMigrationsBuilder.() -> Unit,
): ConfigMigrations =
    ConfigMigrationsBuilder(
        targetVersion = targetVersion,
        backupByDefault = backupByDefault,
    ).apply(block).build()
