package dev.pandasystems.pandalib.config.store

import dev.pandasystems.pandalib.config.ConfigManager
import dev.pandasystems.pandalib.config.codecs.TomlConfigCodec
import dev.pandasystems.pandalib.config.migration.ConfigVersion
import dev.pandasystems.pandalib.config.migration.configMigrations
import kotlinx.serialization.Serializable
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
@ConfigVersion(2)
private data class FileMigratedConfig(
    val host: String = "localhost",
    val maxPlayers: Int = 20,
)

class FileConfigStoreTest {
    private lateinit var tempDir: Path

    @BeforeTest
    fun setUp() {
        tempDir = createTempDirectory("pandalib-config-test")
    }

    @AfterTest
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `exists is false before anything has been written`() {
        val store = FileConfigStore(tempDir.resolve("config.json"))

        assertFalse(store.exists())
    }

    @Test
    fun `writeAtomically creates missing parent directories`() {
        val path = tempDir.resolve("nested/deeper/config.json")
        val store = FileConfigStore(path)

        store.writeAtomically("hello".encodeToByteArray())

        assertTrue(path.exists())
        assertEquals("hello", path.readText())
    }

    @Test
    fun `writeAtomically overwrites existing content and leaves no temp files behind`() {
        val path = tempDir.resolve("config.json")
        val store = FileConfigStore(path)

        store.writeAtomically("first".encodeToByteArray())
        store.writeAtomically("second".encodeToByteArray())

        assertEquals("second", path.readText())
        val leftoverTempFiles = tempDir.listDirectoryEntries("config.json.*.tmp")
        assertTrue(leftoverTempFiles.isEmpty())
    }

    @Test
    fun `read returns exactly the bytes that were written`() {
        val path = tempDir.resolve("config.json")
        val store = FileConfigStore(path)
        store.writeAtomically(byteArrayOf(1, 2, 3))

        assertContentEquals(byteArrayOf(1, 2, 3), store.read())
    }

    @Test
    fun `exists is true once content has been written`() {
        val store = FileConfigStore(tempDir.resolve("config.json"))
        store.writeAtomically("data".encodeToByteArray())

        assertTrue(store.exists())
    }

    @Test
    fun `backup writes distinct backup files atomically without overwriting prior backups`() {
        val path = tempDir.resolve("config.json")
        val store = FileConfigStore(path)

        store.backup("v0", "first-backup".encodeToByteArray())
        store.backup("v0", "second-backup".encodeToByteArray())
        store.backup("v0", "third-backup".encodeToByteArray())

        assertEquals("first-backup", tempDir.resolve("config.json.v0.bak").readText())
        assertEquals("second-backup", tempDir.resolve("config.json.v0.1.bak").readText())
        assertEquals("third-backup", tempDir.resolve("config.json.v0.2.bak").readText())
        assertTrue(tempDir.listDirectoryEntries("*.tmp").isEmpty())
    }

    @Test
    fun `FileConfigStore writes v0 backup alongside migrated v2 toml config`() {
        val path = tempDir.resolve("config.toml")
        val store = FileConfigStore(path)
        val originalBytes = """
            host = "play.example.com"
            max_players = 32
        """.trimIndent().encodeToByteArray()
        store.writeAtomically(originalBytes)

        val handle = ConfigManager.load(
            store = store,
            default = { FileMigratedConfig() },
            codec = TomlConfigCodec(),
            migrations = configMigrations {
                migrate(0, 1) { rename("max_players", "maxPlayers") }
                migrate(1, 2) { set("maxPlayers", (getInt("maxPlayers") ?: 20) + 8) }
            },
        )

        assertEquals(FileMigratedConfig(host = "play.example.com", maxPlayers = 40), handle.value)
        val backupPath = tempDir.resolve("config.toml.v0.bak")
        assertTrue(backupPath.exists())
        assertContentEquals(originalBytes, backupPath.readBytes())
        val updatedDoc = TomlConfigCodec().parseDocument(path.readBytes())
        assertEquals("2", updatedDoc["configVersion"]?.let { (it as dev.pandasystems.pandalib.config.document.ConfigPrimitive).content })
    }
}
