package dev.pandasystems.pandalib.config.store

interface ConfigStore {
    val id: String
        get() = "${this::class.qualifiedName}@${System.identityHashCode(this)}"

    fun exists(): Boolean

    fun read(): ByteArray

    fun writeAtomically(content: ByteArray)

    fun delete() {}

    fun backup(label: String, content: ByteArray) {}

    fun resolveSchemaReference(directory: String, fileName: String?): String? = null

    fun resolveSchemaId(directory: String, fileName: String?): String? = null

    fun readSchema(directory: String, fileName: String?): ByteArray? = null

    fun writeSchema(directory: String, fileName: String?, content: ByteArray) {}

    fun backupSchema(directory: String, fileName: String?, label: String, content: ByteArray) {}

    fun deleteSchema(directory: String, fileName: String?) {}
}

internal fun normalizeSchemaDirectory(directory: String): String {
    var clean = directory.replace('\\', '/').trim()
    while (clean.startsWith("./")) {
        clean = clean.removePrefix("./")
    }
    return clean.trim('/')
}

internal fun resolveSchemaFileName(configFileName: String, customFileName: String?): String {
    if (customFileName != null) return customFileName
    val base = configFileName.substringBeforeLast('.', configFileName).ifBlank { configFileName }
    return "$base.schema.json"
}

internal fun formatRelativeSchemaReference(
    configFileName: String,
    directory: String,
    customFileName: String?,
): String {
    val cleanDir = normalizeSchemaDirectory(directory)
    val resolvedName = resolveSchemaFileName(configFileName, customFileName)
    return if (cleanDir.isEmpty() || cleanDir == ".") {
        "./$resolvedName"
    } else {
        "./$cleanDir/$resolvedName"
    }
}
