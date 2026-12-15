package dev.pandasystems.pandalib.config.engine

import dev.pandasystems.pandalib.config.ConfigNodeSpec
import dev.pandasystems.pandalib.config.ancestry
import dev.pandasystems.pandalib.config.effectiveVersion
import dev.pandasystems.pandalib.config.versioning
import java.util.*

internal fun validateSpecNode(node: ConfigNodeSpec<*>) {
    if (node.versioning != null && !node.codec.supportsDocumentParsing) {
        throw UnsupportedOperationException(
            "Config versioning and tree migrations require a codec with document parsing support, " +
                "got ${node.codec::class.qualifiedName}",
        )
    }

    val properAncestors = traverseProperAncestors(node, checkCycles = true)
    for (ancestor in properAncestors) {
        if (ancestor.store.id == node.store.id) {
            require(node.versioning != null && node.effectiveVersion > ancestor.effectiveVersion) {
                "Same-store ancestor for '${node.store.id}' must have a strictly lower version " +
                    "(${ancestor.effectiveVersion}) than child (${node.effectiveVersion})"
            }
            if (!node.codec.supportsDocumentParsing || !ancestor.codec.supportsDocumentParsing) {
                throw UnsupportedOperationException(
                    "Same-store config ancestry requires codecs with document parsing support",
                )
            }
        }
    }
}

internal fun collectProperAncestors(root: ConfigNodeSpec<*>): List<ConfigNodeSpec<*>> =
    traverseProperAncestors(root, checkCycles = false)

private fun traverseProperAncestors(
    root: ConfigNodeSpec<*>,
    checkCycles: Boolean,
): List<ConfigNodeSpec<*>> {
    val visiting = if (checkCycles) {
        Collections.newSetFromMap(IdentityHashMap<ConfigNodeSpec<*>, Boolean>())
    } else {
        null
    }
    val visited = Collections.newSetFromMap(IdentityHashMap<ConfigNodeSpec<*>, Boolean>())
    val properAncestors = mutableListOf<ConfigNodeSpec<*>>()

    fun visit(current: ConfigNodeSpec<*>, isRoot: Boolean) {
        if (visiting != null && !visiting.add(current)) {
            throw IllegalArgumentException("Cycle detected in config ancestry graph")
        }
        if (visited.add(current)) {
            if (!isRoot) {
                properAncestors.add(current)
            }
            current.ancestry?.ancestors.orEmpty().forEach { parent ->
                visit(parent, isRoot = false)
            }
        }
        visiting?.remove(current)
    }

    visit(root, isRoot = true)
    return properAncestors
}
