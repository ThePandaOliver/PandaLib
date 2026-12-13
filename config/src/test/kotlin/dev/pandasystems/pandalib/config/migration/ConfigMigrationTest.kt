package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.ConfigManager
import dev.pandasystems.pandalib.config.codecs.*
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.*

@Serializable
@ConfigVersion(1)
private data class V1SimpleConfig(
    val host: String = "localhost",
    val port: Int = 25565,
)

@Serializable
@ConfigVersion(value = 2, field = "schemaVersion", comment = "Custom version notice")
private data class CustomVersionFieldConfig(
    val enabled: Boolean = true,
)

@Serializable
private data class PlainConfig(
    val name: String = "default",
    val count: Int = 10,
)

@Serializable
@ConfigVersion(0)
private data class ExplicitZeroConfig(
    val greeting: String = "hi",
)

@Serializable
private data class V2TypedIntermediate(
    val title: String = "default",
    val limit: Int = 10,
    val nested: NestedSection = NestedSection(),
    val tags: List<String> = emptyList(),
)

@Serializable
private data class NestedSection(
    @ConfigComment("Nested threshold value")
    val threshold: Double = 0.5,
)

@Serializable
@ConfigVersion(3)
private data class V3TargetConfig(
    @ConfigComment("Display title")
    val title: String = "default",
    val maxLimit: Int = 10,
    val nested: NestedSection = NestedSection(),
    val tags: List<String> = emptyList(),
)

@Serializable
@ConfigVersion(1)
private data class CollidingVersionFieldConfig(
    val configVersion: Int = 1,
)

class ConfigMigrationTest {
    private val allCodecs: List<ConfigCodec> = listOf(
        JsonConfigCodec(),
        JsoncConfigCodec(),
        Json5ConfigCodec(),
        TomlConfigCodec(),
        YamlConfigCodec(),
    )

    @Test
    fun `versioning stamps field respects explicit version places TOML version before tables and treats missing as v0`() {
        val v1Store = InMemoryConfigStore()
        val v1Handle = ConfigManager.load(v1Store, default = { V1SimpleConfig() }, codec = JsonConfigCodec())
        assertEquals(1, v1Handle.version)
        assertEquals(1, JsonConfigCodec().parseDocument(v1Store.read())["configVersion"]?.jsonPrimitive?.int)

        val reloaded = ConfigManager.load(v1Store, default = { V1SimpleConfig() }, codec = JsonConfigCodec())
        assertEquals(1, v1Store.writeCount)
        assertEquals(v1Handle.value, reloaded.value)

        val customStore = InMemoryConfigStore()
        ConfigManager.load(
            customStore,
            default = { CustomVersionFieldConfig(enabled = false) },
            codec = TomlConfigCodec(),
            comments = CommentMode.INLINE_ONLY,
        )
        val customDoc = TomlConfigCodec().parseDocument(customStore.read())
        assertEquals(2, customDoc["schemaVersion"]?.jsonPrimitive?.int)
        assertNull(customDoc["configVersion"])
        assertTrue(customStore.read().decodeToString().contains("Custom version notice"))

        val explicitStore = InMemoryConfigStore()
        val explicitHandle = ConfigManager.load(
            explicitStore,
            default = { PlainConfig() },
            codec = JsonConfigCodec(),
            version = 4,
        )
        assertEquals(4, explicitHandle.version)
        assertEquals(4, JsonConfigCodec().parseDocument(explicitStore.read())["configVersion"]?.jsonPrimitive?.int)

        val tomlStore = InMemoryConfigStore()
        ConfigManager.load(tomlStore, default = { V3TargetConfig() }, codec = TomlConfigCodec())
        val tomlText = tomlStore.read().decodeToString()
        assertTrue(tomlText.indexOf("configVersion") in 0 until tomlText.indexOf("[nested]"))

        val unversionedStore = InMemoryConfigStore("""{"greeting":"from-v0"}""".encodeToByteArray())
        val zeroHandle = ConfigManager.load(unversionedStore, default = { ExplicitZeroConfig() })
        assertEquals("from-v0", zeroHandle.value.greeting)
        assertEquals(0, unversionedStore.writeCount)

        val nullVersionStore = InMemoryConfigStore("""{"configVersion":null,"greeting":"from-null"}""".encodeToByteArray())
        val nullHandle = ConfigManager.load(nullVersionStore, default = { ExplicitZeroConfig() })
        assertEquals("from-null", nullHandle.value.greeting)
    }

    @Test
    fun `mixed DSL and typed migration chain succeeds across all codecs with backups and events`() {
        val unversionedDocuments = mapOf(
            "json" to """{"legacy_title":"World","legacy_limit":25,"obsolete":true,"tags":["a"],"nested":{"threshold":0.75}}""",
            "jsonc" to """
                {
                  // legacy comment
                  "legacy_title": "World",
                  "legacy_limit": 25,
                  "obsolete": true,
                  "tags": ["a"],
                  "nested": { "threshold": 0.75, },
                }
            """.trimIndent(),
            "json5" to """
                {
                  legacy_title: 'World',
                  legacy_limit: 25,
                  obsolete: true,
                  tags: ['a',],
                  nested: { threshold: .75, },
                }
            """.trimIndent(),
            "toml" to """
                legacy_title = "World"
                legacy_limit = 25
                obsolete = true
                tags = ["a"]

                [nested]
                threshold = 0.75
            """.trimIndent(),
            "yaml" to """
                legacy_title: World
                legacy_limit: 25
                obsolete: true
                tags:
                  - a
                nested:
                  threshold: 0.75
            """.trimIndent(),
        )

        allCodecs.forEach { codec ->
            val events = mutableListOf<ConfigMigrationEvent>()
            val migrations = configMigrations {
                onMigrated { events.add(it) }
                migrate(from = 0, to = 1) {
                    rename("legacy_title", "title")
                    rename("legacy_limit", "limit")
                    remove("obsolete")
                    transformArray("tags") { it.add(JsonPrimitive("b")) }
                }
                migrateTyped<V2TypedIntermediate, V2TypedIntermediate>(from = 1, to = 2) { v1 ->
                    v1.copy(limit = v1.limit * 2)
                }
                migrate(from = 2, to = 3) {
                    rename("limit", "maxLimit")
                    setIfAbsent("nested.threshold", 0.5)
                }
            }

            val store = InMemoryConfigStore(
                initialContent = unversionedDocuments.getValue(codec.formatName).encodeToByteArray(),
                name = "app.${codec.formatName}",
            )

            val handle = ConfigManager.load(
                store = store,
                default = { V3TargetConfig() },
                codec = codec,
                migrations = migrations,
            )

            assertEquals("World", handle.value.title, codec.formatName)
            assertEquals(50, handle.value.maxLimit, codec.formatName)
            assertEquals(0.75, handle.value.nested.threshold, codec.formatName)
            assertEquals(listOf("a", "b"), handle.value.tags, codec.formatName)
            assertEquals(1, store.writeCount, codec.formatName)
            assertEquals(1, store.backups.size, codec.formatName)
            assertEquals("v0", store.backups.single().first, codec.formatName)
            assertEquals(listOf(ConfigMigrationEvent(0, 3, listOf(0 to 1, 1 to 2, 2 to 3), true)), events)
            assertTrue(store.read().decodeToString().contains("./.schemas/app.schema.json"), codec.formatName)

            val reloaded = ConfigManager.load(
                store = store,
                default = { V3TargetConfig() },
                codec = codec,
                migrations = migrations,
            )
            assertEquals(handle.value, reloaded.value, codec.formatName)
            assertEquals(1, store.writeCount, codec.formatName)
        }
    }

    @Test
    fun `downgrade policies handle newer config versions cleanly`() {
        val futureJson = """{"${'$'}schema":"./s.json","configVersion":5,"host":"future.local","port":9999}""".encodeToByteArray()

        val failStore = InMemoryConfigStore(futureJson)
        val downgradeEx = assertFailsWith<ConfigDowngradeException> {
            ConfigManager.load(failStore, default = { V1SimpleConfig() })
        }
        assertEquals(5, downgradeEx.fileVersion)
        assertEquals(1, downgradeEx.supportedVersion)
        assertEquals(0, failStore.writeCount)

        val lenientStore = InMemoryConfigStore(futureJson)
        val lenientMigrations = configMigrations { downgradePolicy = DowngradePolicy.LOAD_LENIENT }
        val lenientHandle = ConfigManager.load(
            lenientStore,
            default = { V1SimpleConfig() },
            migrations = lenientMigrations,
        )
        assertEquals(V1SimpleConfig(host = "future.local", port = 9999), lenientHandle.value)
        assertEquals(0, lenientStore.writeCount)

        val resetStore = InMemoryConfigStore(futureJson)
        val resetMigrations = configMigrations { downgradePolicy = DowngradePolicy.BACKUP_AND_RESET }
        val resetHandle = ConfigManager.load(
            resetStore,
            default = { V1SimpleConfig() },
            migrations = resetMigrations,
        )
        assertEquals(V1SimpleConfig(), resetHandle.value)
        assertEquals(1, resetStore.writeCount)
        assertContentEquals(futureJson, resetStore.backupFor("v5"))
    }

    @Test
    fun `ConfigMigrationScope handles path manipulation copy move and transforms`() {
        val migrations = configMigrations {
            migrate(from = 0, to = 1) {
                set("nested.speed", (getInt("legacySpeed") ?: 10) / 2.0)
                setIfAbsent("nested.speed", 99.0)
                setIfAbsent("host", "migrated.local")
                copy("host", "backupHost")
                move("backupHost", "movedHost")
                assertTrue(contains("movedHost"))
                transformObject("meta") {
                    set("upgraded", true)
                }
                remove("movedHost")
                remove("legacySpeed")
                remove("meta")
                set("port", (getLong("port") ?: 25565L).toInt() + 1)
            }
        }
        val store = InMemoryConfigStore("""{"legacySpeed":20,"port":25565,"meta":{"tag":"v0"}}""".encodeToByteArray())
        val handle = ConfigManager.load(store, default = { V1SimpleConfig() }, migrations = migrations)

        assertEquals(V1SimpleConfig(host = "migrated.local", port = 25566), handle.value)
    }

    @Test
    fun `validation and migration errors fail cleanly without corrupting store`() {
        listOf(
            """{"configVersion":-1}""",
            """{"configVersion":1.5}""",
            """{"configVersion":"1"}""",
            """{"configVersion":true}""",
            """{"configVersion":{"v":1}}""",
        ).forEach { invalid ->
            assertFailsWith<InvalidConfigVersionException>(invalid) {
                ConfigManager.load(InMemoryConfigStore(invalid.encodeToByteArray()), default = { V1SimpleConfig() })
            }
        }

        val missingPathEx = assertFailsWith<MissingMigrationPathException> {
            ConfigManager.load(
                InMemoryConfigStore("""{"host":"legacy"}""".encodeToByteArray()),
                default = { V1SimpleConfig() },
            )
        }
        assertEquals(0, missingPathEx.fromVersion)
        assertEquals(1, missingPathEx.toVersion)

        val rawBeforeFailure = """{"host":"legacy"}""".encodeToByteArray()
        val failedStepStore = InMemoryConfigStore(rawBeforeFailure)
        val failingMigrations = configMigrations {
            migrate(0, 1) { error("boom") }
        }
        assertFailsWith<ConfigMigrationStepException> {
            ConfigManager.load(failedStepStore, default = { V1SimpleConfig() }, migrations = failingMigrations)
        }
        assertEquals(0, failedStepStore.writeCount)
        assertTrue(failedStepStore.backups.isEmpty())
        assertContentEquals(rawBeforeFailure, failedStepStore.read())

        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(InMemoryConfigStore(), default = { V1SimpleConfig() }, version = 99)
        }
        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(InMemoryConfigStore(), default = { CollidingVersionFieldConfig() })
        }
        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(
                InMemoryConfigStore(),
                default = { PlainConfig() },
                migrations = configMigrations { migrate(0, 1) {} },
            )
        }
        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(
                InMemoryConfigStore(),
                default = { V1SimpleConfig() },
                migrations = configMigrations { migrate(0, 2) {} },
            )
        }
        assertFailsWith<UnsupportedOperationException> {
            val nonDocumentCodec = object : ConfigCodec {
                override val formatName: String = "custom"
                override fun <T> encode(
                    serializer: SerializationStrategy<T>,
                    value: T,
                    options: dev.pandasystems.pandalib.config.codecs.EncodeOptions,
                ): ByteArray = ByteArray(0)
                override fun <T> decode(deserializer: DeserializationStrategy<T>, bytes: ByteArray): T =
                    error("unused")
            }
            ConfigManager.load(InMemoryConfigStore(), default = { V1SimpleConfig() }, codec = nonDocumentCodec)
        }
        assertFalse(configMigrations(backupBeforeMigrate = false) {}.backupBeforeMigrate)
    }
}
