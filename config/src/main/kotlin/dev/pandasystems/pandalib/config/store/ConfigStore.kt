package dev.pandasystems.pandalib.config.store

interface ConfigStore {
    fun exists(): Boolean

    fun read(): ByteArray

    fun writeAtomically(content: ByteArray)

    fun backup(label: String, content: ByteArray) {}

    fun resolveSchemaReference(directory: String, fileName: String?): String? = null

    fun writeSchema(directory: String, fileName: String?, content: ByteArray) {}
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
