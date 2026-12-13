package dev.pandasystems.pandalib.config.store

class InMemoryConfigStore(
    initialContent: ByteArray? = null,
    private val name: String = "config",
) : ConfigStore {
    private var content: ByteArray? = initialContent?.copyOf()
    private val recordedBackups = mutableListOf<Pair<String, ByteArray>>()

    var writeCount: Int = 0
        private set

    var schemaContent: ByteArray? = null
        private set

    var schemaWriteCount: Int = 0
        private set

    val backups: List<Pair<String, ByteArray>>
        get() = recordedBackups.toList()

    fun backupFor(label: String): ByteArray? =
        recordedBackups.lastOrNull { it.first == label }?.second

    override fun exists(): Boolean = content != null

    override fun read(): ByteArray =
        content ?: error("InMemoryConfigStore has no content to read")

    override fun writeAtomically(content: ByteArray) {
        this.content = content.copyOf()
        writeCount++
    }

    override fun backup(label: String, content: ByteArray) {
        recordedBackups.add(label to content.copyOf())
    }

    override fun resolveSchemaReference(directory: String, fileName: String?): String =
        formatRelativeSchemaReference(name, directory, fileName)

    override fun writeSchema(directory: String, fileName: String?, content: ByteArray) {
        if (schemaContent?.contentEquals(content) == true) {
            return
        }
        schemaContent = content.copyOf()
        schemaWriteCount++
    }
}
