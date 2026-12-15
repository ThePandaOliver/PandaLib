package dev.pandasystems.pandalib.config.store

class InMemoryConfigStore(
    initialContent: ByteArray? = null,
    private val name: String = "config",
) : ConfigStore {
    override val id: String = "in-memory:$name:${System.identityHashCode(this)}"

    private var content: ByteArray? = initialContent?.copyOf()
    private val recordedBackups = mutableListOf<Pair<String, ByteArray>>()
    private val recordedSchemaBackups = mutableListOf<Pair<String, ByteArray>>()

    var writeCount: Int = 0
        private set

    var deleteCount: Int = 0
        private set

    var schemaContent: ByteArray? = null
        private set

    var schemaWriteCount: Int = 0
        private set

    var schemaDeleteCount: Int = 0
        private set

    val backups: List<Pair<String, ByteArray>>
        get() = recordedBackups.toList()

    val schemaBackups: List<Pair<String, ByteArray>>
        get() = recordedSchemaBackups.toList()

    fun backupFor(label: String): ByteArray? =
        recordedBackups.lastOrNull { it.first == label }?.second

    fun schemaBackupFor(label: String): ByteArray? =
        recordedSchemaBackups.lastOrNull { it.first == label }?.second

    override fun exists(): Boolean = content != null

    override fun read(): ByteArray =
        content ?: error("InMemoryConfigStore has no content to read")

    override fun writeAtomically(content: ByteArray) {
        this.content = content.copyOf()
        writeCount++
    }

    override fun delete() {
        content = null
        deleteCount++
    }

    override fun backup(label: String, content: ByteArray) {
        recordedBackups.add(label to content.copyOf())
    }

    override fun resolveSchemaReference(directory: String, fileName: String?): String =
        formatRelativeSchemaReference(name, directory, fileName)

    override fun resolveSchemaId(directory: String, fileName: String?): String =
        "$id:${resolveSchemaReference(directory, fileName)}"

    override fun readSchema(directory: String, fileName: String?): ByteArray? =
        schemaContent?.copyOf()

    override fun writeSchema(directory: String, fileName: String?, content: ByteArray) {
        if (schemaContent?.contentEquals(content) == true) {
            return
        }
        schemaContent = content.copyOf()
        schemaWriteCount++
    }

    override fun backupSchema(directory: String, fileName: String?, label: String, content: ByteArray) {
        recordedSchemaBackups.add(label to content.copyOf())
    }

    override fun deleteSchema(directory: String, fileName: String?) {
        schemaContent = null
        schemaDeleteCount++
    }
}
