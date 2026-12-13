package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.ConfigManager
import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.document.ConfigLong
import dev.pandasystems.pandalib.config.document.ConfigString
import dev.pandasystems.pandalib.config.document.configArray
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationStrategy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Serializable
@ConfigVersion(1)
private data class MarkedV1Config(
    val host: String = "localhost",
    val port: Int = 25565,
)

@Serializable
@ConfigVersion(value = 2, field = "schemaVersion", comment = "Custom version notice")
private data class CustomFieldConfig(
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
private data class V1TypedModel(
    val firstName: String = "Panda",
    val lastName: String = "Dev",
    val maxPlayers: Int = 20,
)

@Serializable
private data class V2TypedModel(
    val fullName: String = "Panda Dev",
    val capacity: Int = 20,
)

@Serializable
@ConfigVersion(3)
private data class V3FinalModel(
    val fullName: String = "Panda Dev",
    val capacity: Int = 20,
    val physics: PhysicsSection = PhysicsSection(),
    val flags: List<String> = emptyList(),
)

@Serializable
private data class PhysicsSection(
    val speed: Double = 1.0,
    val gravity: Double = 9.81,
)

@Serializable
private data class TreeDslTarget(
    val fullName: String = "Panda Dev",
    val capacity: Int = 20,
    val physics: PhysicsSection = PhysicsSection(),
    val flags: List<String> = emptyList(),
)

@Serializable
@ConfigVersion(1)
private data class CollidingFieldConfig(
    val configVersion: Int = 1,
)

class ConfigVersioningAndMigrationTest {
    @Test
    fun `ConfigVersion marks empty store with version field and reports version on handle`() {
        val store = InMemoryConfigStore()
        val codec = JsonConfigCodec()

        val handle = ConfigManager.load(store, default = { MarkedV1Config() }, codec = codec)

        assertEquals(1, handle.version)
        assertEquals(MarkedV1Config(), handle.value)
        val parsed = codec.parseDocument(store.read())
        assertEquals(ConfigLong(1L), parsed["configVersion"])
        assertEquals(ConfigString("localhost"), parsed["host"])
    }

    @Test
    fun `explicit version on ConfigManager load works without annotation`() {
        val store = InMemoryConfigStore()
        val codec = JsonConfigCodec()

        val handle = ConfigManager.load(store, default = { PlainConfig() }, codec = codec, version = 2)

        assertEquals(2, handle.version)
        val parsed = codec.parseDocument(store.read())
        assertEquals(ConfigLong(2L), parsed["configVersion"])
    }

    @Test
    fun `loading matching version does not rewrite store and save preserves version entry`() {
        val store = InMemoryConfigStore()
        val codec = JsonConfigCodec()
        ConfigManager.load(store, default = { MarkedV1Config() }, codec = codec)
        assertEquals(1, store.writeCount)

        val reloaded = ConfigManager.load(store, default = { MarkedV1Config() }, codec = codec)
        assertEquals(1, store.writeCount)
        assertEquals(MarkedV1Config(), reloaded.value)

        reloaded.update { it.copy(port = 19132) }
        reloaded.save()

        val parsed = codec.parseDocument(store.read())
        assertEquals(ConfigLong(1L), parsed["configVersion"])
        assertEquals(ConfigLong(19132L), parsed["port"])
    }

    @Test
    fun `custom version field and comment work cleanly`() {
        val store = InMemoryConfigStore()
        val codec = JsonConfigCodec()

        val handle = ConfigManager.load(store, default = { CustomFieldConfig(enabled = false) }, codec = codec)

        assertEquals(2, handle.version)
        val doc = codec.parseDocument(store.read())
        assertEquals(ConfigLong(2L), doc["schemaVersion"])
        assertNull(doc["configVersion"])
    }

    @Test
    fun `unversioned existing file is assumed to be version 0`() {
        val store = InMemoryConfigStore("""{"greeting":"custom"}""".encodeToByteArray())
        val codec = JsonConfigCodec()

        val zeroHandle = ConfigManager.load(store, default = { ExplicitZeroConfig() }, codec = codec)
        assertEquals("custom", zeroHandle.value.greeting)
        assertEquals(0, store.writeCount)

        val nullVersionStore = InMemoryConfigStore("""{"configVersion":null,"greeting":"from-null"}""".encodeToByteArray())
        val nullHandle = ConfigManager.load(nullVersionStore, default = { ExplicitZeroConfig() }, codec = codec)
        assertEquals("from-null", nullHandle.value.greeting)
        assertEquals(0, nullVersionStore.writeCount)
    }

    @Test
    fun `unversioned existing file throws MissingMigrationPathException if target is v1 without 0 to 1 step`() {
        val store = InMemoryConfigStore("""{"host":"legacy"}""".encodeToByteArray())

        val ex = assertFailsWith<MissingMigrationPathException> {
            ConfigManager.load(store, default = { MarkedV1Config() })
        }

        assertEquals(0, ex.fromVersion)
        assertEquals(1, ex.toVersion)
    }

    @Test
    fun `supports mixed DSL and typed migration chain from v0 to v3`() {
        val legacyJson = """
            {
              "first_name": "Olive",
              "last_name": "Panda",
              "max_players": 50,
              "speed": 25,
              "obsolete": true,
              "flags": ["a", "b"],
              "meta": { "tag": "v0" }
            }
        """.trimIndent().encodeToByteArray()
        val store = InMemoryConfigStore(legacyJson)
        val codec = JsonConfigCodec()
        val events = mutableListOf<ConfigMigrationEvent>()

        val migrations = configMigrations {
            onMigrated { events.add(it) }

            migrate(from = 0, to = 1) {
                rename("first_name", "firstName")
                rename("last_name", "lastName")
                rename("max_players", "maxPlayers")
                remove("obsolete")
                transformInt("speed") { value(it / 10.0) }
                transformObject("meta") {
                    set("migratedAt", 1)
                }
                transformArray("flags") { items ->
                    items.add(value("c"))
                }
            }

            migrateTyped<V1TypedModel, V2TypedModel>(from = 1, to = 2) { v1 ->
                V2TypedModel(
                    fullName = "${v1.firstName} ${v1.lastName}",
                    capacity = v1.maxPlayers,
                )
            }

            migrate(from = 2, to = 3) {
                set("physics.speed", 3.5)
                setIfAbsent("physics.gravity", 9.81)
                set("flags", configArray(ConfigString("typed-reset")))
            }
        }

        val handle = ConfigManager.load(
            store = store,
            default = { V3FinalModel() },
            codec = codec,
            migrations = migrations,
        )

        assertEquals(
            V3FinalModel(
                fullName = "Olive Panda",
                capacity = 50,
                physics = PhysicsSection(speed = 3.5, gravity = 9.81),
                flags = listOf("typed-reset"),
            ),
            handle.value,
        )
        assertEquals(1, events.size)
        assertEquals(ConfigMigrationEvent(0, 3, listOf(0 to 1, 1 to 2, 2 to 3), backedUp = true), events.single())
        assertEquals(listOf("v0"), store.backups.map { it.first })
        assertEquals(legacyJson.decodeToString(), store.backupFor("v0")?.decodeToString())
        assertEquals(ConfigLong(3L), codec.parseDocument(store.read())["configVersion"])
    }

    @Test
    fun `tree DSL operations cover move, copy, overwrite, and typed transforms`() {
        val initial = """
            {
              "configVersion": 0,
              "speed": 20,
              "physics": { "gravity": 1.62 },
              "flags": ["keep"]
            }
        """.trimIndent().encodeToByteArray()
        val store = InMemoryConfigStore(initial)

        val migrations = configMigrations(targetVersion = 1) {
            migrate(from = 0, to = 1) {
                transformInt("speed") { value(it / 10.0) }
                move("speed", "physics.speed")
                copy("physics.gravity", "physics.backupGravity")
                assertFalse(move("physics.backupGravity", "physics.gravity", overwrite = false))
                assertTrue(move("physics.backupGravity", "physics.gravity", overwrite = true))
                setIfAbsent("physics.gravity", 9.81)
                assertEquals(1.62, getDouble("physics.gravity"))
                set("fullName", "Moon")
                set("capacity", 8)
                transformArray("flags") { it.add(value("low-g")) }
            }
        }

        val handle = ConfigManager.load(
            store = store,
            default = { TreeDslTarget() },
            version = 1,
            migrations = migrations,
        )

        assertEquals(
            TreeDslTarget(
                fullName = "Moon",
                capacity = 8,
                physics = PhysicsSection(speed = 2.0, gravity = 1.62),
                flags = listOf("keep", "low-g"),
            ),
            handle.value,
        )
    }

    @Test
    fun `BFS chooses shortest migration path when shortcut exists`() {
        val store = InMemoryConfigStore("""{"name":"start","count":1}""".encodeToByteArray())
        val events = mutableListOf<ConfigMigrationEvent>()

        val migrations = configMigrations(targetVersion = 3) {
            onMigrated { events.add(it) }
            migrate(0, 1) { set("count", 10) }
            migrate(1, 2) { set("count", 20) }
            migrate(2, 3) { set("count", 30) }
            migrate(0, 3) { set("count", 300) }
        }

        val handle = ConfigManager.load(
            store = store,
            default = { PlainConfig() },
            version = 3,
            migrations = migrations,
        )

        assertEquals(300, handle.value.count)
        assertEquals(listOf(0 to 3), events.single().executedSteps)
    }

    @Test
    fun `backup policy supports default on, config opt-out, and per-version override`() {
        // 1. Default enabled -> backup created
        val defaultStore = InMemoryConfigStore("""{"name":"a","count":1}""".encodeToByteArray())
        ConfigManager.load(
            store = defaultStore,
            default = { PlainConfig() },
            version = 1,
            migrations = configMigrations {
                migrate(0, 1) { set("count", 2) }
            },
        )
        assertEquals(1, defaultStore.backups.size)

        // 2. Default enabled, step opts out -> no backup created
        val stepOptOutStore = InMemoryConfigStore("""{"name":"a","count":1}""".encodeToByteArray())
        ConfigManager.load(
            store = stepOptOutStore,
            default = { PlainConfig() },
            version = 1,
            migrations = configMigrations {
                migrate(0, 1, backup = false) { set("count", 2) }
            },
        )
        assertTrue(stepOptOutStore.backups.isEmpty())

        // 3. Config opts out, step inherits -> no backup created
        val configOptOutStore = InMemoryConfigStore("""{"name":"a","count":1}""".encodeToByteArray())
        ConfigManager.load(
            store = configOptOutStore,
            default = { PlainConfig() },
            version = 1,
            migrations = configMigrations(backupByDefault = false) {
                migrate(0, 1) { set("count", 2) }
            },
        )
        assertTrue(configOptOutStore.backups.isEmpty())

        // 4. Config opts out, step opts back in -> backup created
        val optBackInSingleStore = InMemoryConfigStore("""{"name":"a","count":1}""".encodeToByteArray())
        ConfigManager.load(
            store = optBackInSingleStore,
            default = { PlainConfig() },
            version = 1,
            migrations = configMigrations(backupByDefault = false) {
                migrate(0, 1, backup = true) { set("count", 2) }
            },
        )
        assertEquals(1, optBackInSingleStore.backups.size)

        // 5. Config opts out, multi-hop chain where one executed step opts in -> backup created
        val optBackInChainStore = InMemoryConfigStore("""{"name":"a","count":1}""".encodeToByteArray())
        var recordedEvent: ConfigMigrationEvent? = null
        ConfigManager.load(
            store = optBackInChainStore,
            default = { PlainConfig() },
            version = 2,
            migrations = configMigrations(backupByDefault = false) {
                onMigrated { recordedEvent = it }
                migrate(0, 1) { set("count", 2) }
                migrate(1, 2, backup = true) { set("count", 3) }
            },
        )
        assertEquals(1, optBackInChainStore.backups.size)
        assertTrue(assertNotNull(recordedEvent).backedUp)

        // 6. Config opts out, path runs only non-backup steps even though an unexecuted step has backup=true
        val optBackInOtherBranchStore = InMemoryConfigStore("""{"configVersion":1,"name":"a","count":1}""".encodeToByteArray())
        ConfigManager.load(
            store = optBackInOtherBranchStore,
            default = { PlainConfig() },
            version = 2,
            migrations = configMigrations(backupByDefault = false) {
                migrate(0, 1, backup = true) { set("count", 2) }
                migrate(1, 2) { set("count", 3) }
            },
        )
        assertTrue(optBackInOtherBranchStore.backups.isEmpty())
    }

    @Test
    fun `failing migration step leaves store and backups untouched`() {
        val originalBytes = """{"name":"safe","count":5}""".encodeToByteArray()
        val store = InMemoryConfigStore(originalBytes)

        val ex = assertFailsWith<ConfigMigrationStepException> {
            ConfigManager.load(
                store = store,
                default = { PlainConfig() },
                version = 1,
                migrations = configMigrations {
                    migrate(0, 1) { error("boom") }
                },
            )
        }

        assertEquals(0, ex.fromVersion)
        assertEquals(1, ex.toVersion)
        assertEquals(0, store.writeCount)
        assertTrue(store.backups.isEmpty())
        assertEquals(originalBytes.decodeToString(), store.read().decodeToString())
    }

    @Test
    fun `downgrade policies behave as configured`() {
        val futureBytes = """{"configVersion":5,"name":"future","count":99}""".encodeToByteArray()

        // Default FAIL
        val failStore = InMemoryConfigStore(futureBytes)
        val downgradeEx = assertFailsWith<ConfigDowngradeException> {
            ConfigManager.load(failStore, default = { PlainConfig() }, version = 2)
        }
        assertEquals(5, downgradeEx.fileVersion)
        assertEquals(2, downgradeEx.supportedVersion)
        assertEquals(0, failStore.writeCount)

        // LOAD_LENIENT
        val lenientStore = InMemoryConfigStore(futureBytes)
        val lenientHandle = ConfigManager.load(
            store = lenientStore,
            default = { PlainConfig() },
            version = 2,
            migrations = configMigrations {
                downgradePolicy = DowngradePolicy.LOAD_LENIENT
            },
        )
        assertEquals(PlainConfig(name = "future", count = 99), lenientHandle.value)
        assertEquals(0, lenientStore.writeCount)

        // BACKUP_AND_RESET
        val resetStore = InMemoryConfigStore(futureBytes)
        val resetHandle = ConfigManager.load(
            store = resetStore,
            default = { PlainConfig(name = "fresh", count = 1) },
            version = 2,
            migrations = configMigrations {
                downgradePolicy = DowngradePolicy.BACKUP_AND_RESET
            },
        )
        assertEquals(PlainConfig(name = "fresh", count = 1), resetHandle.value)
        assertEquals(1, resetStore.writeCount)
        assertEquals(futureBytes.decodeToString(), resetStore.backupFor("v5")?.decodeToString())
    }

    @Test
    fun `rejects invalid version configurations and malformed version fields`() {
        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(
                store = InMemoryConfigStore(),
                default = { MarkedV1Config() },
                version = 2,
            )
        }

        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(
                store = InMemoryConfigStore(),
                default = { PlainConfig() },
                migrations = configMigrations {
                    migrate(0, 1) {}
                },
            )
        }

        assertFailsWith<IllegalArgumentException> {
            ConfigManager.load(
                store = InMemoryConfigStore(),
                default = { CollidingFieldConfig() },
            )
        }

        assertFailsWith<IllegalArgumentException> {
            configMigrations(targetVersion = 2) {
                migrate(0, 1) {}
            }
        }

        assertFailsWith<IllegalArgumentException> {
            configMigrations {
                migrate(2, 1) {}
            }
        }

        assertFailsWith<IllegalArgumentException> {
            configMigrations {
                migrate(0, 1) {}
                migrate(0, 1) {}
            }
        }

        assertFailsWith<InvalidConfigVersionException> {
            ConfigManager.load(
                store = InMemoryConfigStore("""{"configVersion":"1","host":"a"}""".encodeToByteArray()),
                default = { MarkedV1Config() },
            )
        }

        assertFailsWith<InvalidConfigVersionException> {
            ConfigManager.load(
                store = InMemoryConfigStore("""{"configVersion":-1,"host":"a"}""".encodeToByteArray()),
                default = { MarkedV1Config() },
            )
        }

        val nonDocumentCodec = object : ConfigCodec {
            override val formatName: String = "custom"
            override fun <T> encode(serializer: SerializationStrategy<T>, value: T): ByteArray = ByteArray(0)
            override fun <T> decode(deserializer: DeserializationStrategy<T>, bytes: ByteArray): T =
                error("unused")
        }
        assertFailsWith<UnsupportedOperationException> {
            ConfigManager.load(
                store = InMemoryConfigStore(),
                default = { MarkedV1Config() },
                codec = nonDocumentCodec,
            )
        }
    }
}
