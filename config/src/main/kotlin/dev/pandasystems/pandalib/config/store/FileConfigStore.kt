package dev.pandasystems.pandalib.config.store

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.*
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.readBytes

class FileConfigStore(
    private val path: Path,
) : ConfigStore {
    override fun exists(): Boolean = path.exists()

    override fun read(): ByteArray = path.readBytes()

    override fun writeAtomically(content: ByteArray) {
        writeAtomicallyTo(path, content)
    }

    override fun backup(label: String, content: ByteArray) {
        require(label.isNotBlank()) { "Backup label must not be blank" }
        val directory = path.toAbsolutePath().parent
            ?: throw IOException("Config path must have a parent directory: $path")

        Files.createDirectories(directory)
        val backupPath = resolveBackupPath(directory, label)
        writeAtomicallyTo(backupPath, content)
    }

    override fun resolveSchemaReference(directory: String, fileName: String?): String =
        formatRelativeSchemaReference(path.fileName.toString(), directory, fileName)

    override fun writeSchema(directory: String, fileName: String?, content: ByteArray) {
        val parent = path.toAbsolutePath().parent
            ?: throw IOException("Config path must have a parent directory: $path")
        val cleanDir = normalizeSchemaDirectory(directory)
        val resolvedName = resolveSchemaFileName(path.fileName.toString(), fileName)
        val schemaDir = if (cleanDir.isEmpty() || cleanDir == ".") parent else parent.resolve(cleanDir)
        val target = schemaDir.resolve(resolvedName).normalize()

        if (target.exists() && target.readBytes().contentEquals(content)) {
            return
        }
        writeAtomicallyTo(target, content)
    }

    private fun resolveBackupPath(directory: Path, label: String): Path {
        val sanitized = label.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val primary = directory.resolve("${path.fileName}.$sanitized.bak")
        if (!primary.exists()) return primary

        var index = 1
        while (true) {
            val candidate = directory.resolve("${path.fileName}.$sanitized.$index.bak")
            if (!candidate.exists()) return candidate
            index++
        }
    }

    private fun writeAtomicallyTo(targetPath: Path, content: ByteArray) {
        val absoluteTarget = targetPath.toAbsolutePath()
        val directory = absoluteTarget.parent
            ?: throw IOException("Config path must have a parent directory: $targetPath")

        Files.createDirectories(directory)

        val temporaryPath = Files.createTempFile(
            directory,
            "${absoluteTarget.fileName}.",
            ".tmp",
        )

        try {
            writeAndSync(temporaryPath, content)
            replaceTarget(temporaryPath, absoluteTarget)
        } finally {
            temporaryPath.deleteIfExists()
        }
    }

    private fun writeAndSync(temporaryPath: Path, content: ByteArray) {
        FileChannel.open(
            temporaryPath,
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE,
            StandardOpenOption.TRUNCATE_EXISTING,
        ).use { channel ->
            val buffer = ByteBuffer.wrap(content)

            while (buffer.hasRemaining()) {
                channel.write(buffer)
            }

            channel.force(true)
        }
    }

    private fun replaceTarget(temporaryPath: Path, targetPath: Path) {
        try {
            Files.move(
                temporaryPath,
                targetPath,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporaryPath,
                targetPath,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }
}
