package dev.pandasystems.pandalib.config

import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.codecs.TomlConfigCodec
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.store.FileConfigStore
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.Serializable
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.test.*

@Serializable
private data class SampleConfig(
    val name: String = "default",
    val count: Int = 0,
)

@Serializable
private data class SecondaryConfig(
    val enabled: Boolean = true,
)

class ConfigEngineTest {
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
    fun `load creates default with companion schema and does not rewrite existing store`() {
        val store = InMemoryConfigStore(name = "mymod.json")

        val handle = ConfigEngine.load(store, ::SampleConfig)

        assertEquals(SampleConfig(), handle.value)
        assertEquals("./.schemas/mymod.schema.json", handle.schemaReference)
        assertTrue(store.exists())
        assertEquals(1, store.writeCount)
        assertEquals(1, store.schemaWriteCount)
        assertNotNull(store.schemaContent)

        val reloaded = ConfigEngine.load(store, ::SampleConfig)
        assertEquals(handle.value, reloaded.value)
        assertEquals(1, store.writeCount)
        assertEquals(1, store.schemaWriteCount)
    }

    @Test
    fun `update mutates memory, save persists, and reload discards unsaved edits`() {
        val store = InMemoryConfigStore()
        val codec = JsonConfigCodec()
        val handle = ConfigEngine.load(
            store = store,
            default = ::SampleConfig,
            codec = codec,
            schema = ConfigSchema.Disabled,
        )

        handle.update { it.copy(count = 5) }
        assertEquals(5, handle.value.count)
        assertEquals(1, store.writeCount)

        handle.save()
        assertEquals(2, store.writeCount)
        assertEquals(5, codec.decode(SampleConfig.serializer(), store.read()).count)

        handle.update { it.copy(name = "unsaved") }
        val reloaded = handle.reload()
        assertEquals(SampleConfig(name = "default", count = 5), reloaded)
        assertEquals(reloaded, handle.value)
    }

    @Test
    fun `FileConfigStore writes atomically, backs up into dot-backups, deletes, and manages schemas`() {
        val nestedPath = tempDir.resolve("nested/deeper/config.json")
        val store = FileConfigStore(nestedPath)

        assertFalse(store.exists())
        store.writeAtomically("first".encodeToByteArray())
        store.writeAtomically("second".encodeToByteArray())

        assertTrue(store.exists())
        assertEquals("second", nestedPath.readText())
        assertTrue(nestedPath.parent.listDirectoryEntries("config.json.*.tmp").isEmpty())

        store.backup("v0", "b1".encodeToByteArray())
        store.backup("v0", "b2".encodeToByteArray())
        store.backup("v0", "b3".encodeToByteArray())

        val backupDir = nestedPath.parent.resolve(".backups")
        assertEquals("b1", backupDir.resolve("config.json.v0.bak").readText())
        assertEquals("b2", backupDir.resolve("config.json.v0.1.bak").readText())
        assertEquals("b3", backupDir.resolve("config.json.v0.2.bak").readText())

        store.writeSchema(".schemas", null, """{"type":"object"}""".encodeToByteArray())
        val schemaBytes = store.readSchema(".schemas", null)
        assertNotNull(schemaBytes)
        store.backupSchema(".schemas", null, "v0", schemaBytes)
        assertTrue(backupDir.resolve("config.schema.json.v0.bak").exists())

        store.deleteSchema(".schemas", null)
        assertNull(store.readSchema(".schemas", null))

        store.delete()
        assertFalse(store.exists())
    }

    @Test
    fun `FileConfigStore integration persists config and local schema across handles`() {
        val path = tempDir.resolve("mymod.json")
        val store = FileConfigStore(path)

        val first = ConfigEngine.load(store, ::SampleConfig)
        first.update { it.copy(name = "persisted", count = 42) }
        first.save()

        val schemaPath = tempDir.resolve(".schemas/mymod.schema.json")
        assertTrue(path.exists())
        assertTrue(schemaPath.exists())

        val second = ConfigEngine.load(FileConfigStore(path), ::SampleConfig)
        assertEquals(SampleConfig(name = "persisted", count = 42), second.value)
    }

    @Test
    fun `loadAll manages multiple configs with reloadAll and saveAll`() {
        val primarySpec = configSpec(FileConfigStore(tempDir.resolve("primary.json")), ::SampleConfig)
        val secondarySpec = configSpec(
            FileConfigStore(tempDir.resolve("secondary.toml")),
            ::SecondaryConfig,
            codec = TomlConfigCodec(),
        )

        val loaded = ConfigEngine.loadAll(primarySpec, secondarySpec)
        assertEquals(2, loaded.handles.size)

        loaded[primarySpec].update { it.copy(count = 77) }
        loaded[secondarySpec].update { it.copy(enabled = false) }
        loaded.saveAll()

        loaded[primarySpec].update { it.copy(count = 0) }
        loaded[secondarySpec].update { it.copy(enabled = true) }
        loaded.reloadAll()

        assertEquals(77, loaded[primarySpec].value.count)
        assertEquals(false, loaded[secondarySpec].value.enabled)
    }
}
