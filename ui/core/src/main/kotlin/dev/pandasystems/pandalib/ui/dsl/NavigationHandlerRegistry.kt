package dev.pandasystems.pandalib.ui.dsl

internal class HandlerEntry(
    var enabled: Boolean,
    var onTrigger: () -> Unit
)

class NavigationHandlerRegistry {
    private val backHandlers = ArrayList<HandlerEntry>()
    private val closeHandlers = ArrayList<HandlerEntry>()

    internal fun registerBack(entry: HandlerEntry): () -> Unit {
        backHandlers.add(entry)
        return { backHandlers.remove(entry) }
    }

    internal fun registerClose(entry: HandlerEntry): () -> Unit {
        closeHandlers.add(entry)
        return { closeHandlers.remove(entry) }
    }

    internal fun clear() {
        backHandlers.clear()
        closeHandlers.clear()
    }

    fun dispatchBack(): Boolean {
        for (i in backHandlers.indices.reversed()) {
            val entry = backHandlers[i]
            if (entry.enabled) {
                entry.onTrigger()
                return true
            }
        }
        return false
    }

    fun dispatchClose(): Boolean {
        for (i in closeHandlers.indices.reversed()) {
            val entry = closeHandlers[i]
            if (entry.enabled) {
                entry.onTrigger()
                return true
            }
        }
        return false
    }
}