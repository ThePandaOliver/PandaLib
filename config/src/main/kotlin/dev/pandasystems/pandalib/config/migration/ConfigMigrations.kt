package dev.pandasystems.pandalib.config.migration

class ConfigMigrationStep internal constructor(
    val from: Int,
    val to: Int,
    internal val transform: ConfigMigrationScope.() -> Unit,
)

class ConfigMigrations internal constructor(
    val steps: List<ConfigMigrationStep>,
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

internal class MigrationStepCollector {
    private val steps = mutableListOf<ConfigMigrationStep>()
    private val registeredTransitions = hashSetOf<Pair<Int, Int>>()

    fun add(from: Int, to: Int, block: ConfigMigrationScope.() -> Unit) {
        require(from >= 0) { "Migration source version must be >= 0, was $from" }
        require(to > from) { "Migration target version ($to) must be greater than source version ($from)" }
        require(registeredTransitions.add(from to to)) {
            "Duplicate migration step registered for $from -> $to"
        }
        steps.add(ConfigMigrationStep(from = from, to = to, transform = block))
    }

    fun buildOrNull(): ConfigMigrations? =
        if (steps.isEmpty()) null else ConfigMigrations(steps.toList())
}
