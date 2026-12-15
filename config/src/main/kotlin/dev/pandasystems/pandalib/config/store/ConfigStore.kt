package dev.pandasystems.pandalib.config.store

interface ConfigStore {
    val id: String
        get() = "${this::class.qualifiedName}@${System.identityHashCode(this)}"

    fun exists(): Boolean

    fun read(): ByteArray

    fun writeAtomically(content: ByteArray)

    fun delete() {}

    fun backup(label: String, content: ByteArray) {}
}
