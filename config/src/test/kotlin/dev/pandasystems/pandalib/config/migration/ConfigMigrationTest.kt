package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.ConfigEngine
import dev.pandasystems.pandalib.config.codecs.*
import dev.pandasystems.pandalib.config.configSpec
import dev.pandasystems.pandalib.config.legacyConfigSpec
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.store.FileConfigStore
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.readText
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
private data class NestedSection(
    @ConfigComment("Nested threshold value")
    val threshold: Double = 0.5,
)

@Serializable
@ConfigVersion(2)
private data class TreeTargetConfig(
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

@Serializable
private data class LegacyV0Config(
    val serverHost: String = "localhost",
    val serverPort: Int = 25565,
)

@Serializable
@ConfigVersion(1)
private data class LegacyV1Config(
    val host: String = "localhost",
    val port: Int = 25565,
)

@Serializable
@ConfigVersion(2)
private data class ModernV2Config(
    val address: String = "localhost:25565",
)

@Serializable
private data class LegacyCommonConfig(
    val host: String = "localhost",
    val maxPlayers: Int = 20,
)

@Serializable
private data class LegacyClientConfig(
    val hudScale: Double = 1.0,
)

@Serializable
private data class LegacyDebugConfig(
    val verbose: Boolean = false,
)

@Serializable
@ConfigVersion(2)
private data class CombinedConfig(
    val host: String = "localhost",
    val maxPlayers: Int = 20,
    val hudScale: Double = 1.0,
    val verbose: Boolean = false,
)

@Serializable
@ConfigVersion(1)
private data class UnifiedLegacyConfig(
    val host: String = "localhost",
    val maxPlayers: Int = 20,
    val hudScale: Double = 1.0,
    val showFps: Boolean = false,
)

@Serializable
@ConfigVersion(2)
private data class SplitCommonConfig(
    val host: String = "localhost",
    val maxPlayers: Int = 20,
)

@Serializable
@ConfigVersion(1)
private data class SplitClientConfig(
    val hudScale: Double = 1.0,
    val showFps: Boolean = false,
)

class ConfigMigrationTest {
    private lateinit var tempDir: Path

    private val allCodecs: List<ConfigCodec> = listOf(
        JsonConfigCodec(),
        JsoncConfigCodec(),
        Json5ConfigCodec(),
        TomlConfigCodec(),
        YamlConfigCodec(),
    )

    @BeforeTest
    fun setUp() {
        tempDir = createTempDirectory("pandalib-migration-test")
    }

    @AfterTest
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `in-place tree migrations, unversioned v0, TOML ordering, and dot-backups work across all codecs`() {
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
            val store = InMemoryConfigStore(
                initialContent = unversionedDocuments.getValue(codec.formatName).encodeToByteArray(),
                name = "app.${codec.formatName}",
            )

            val spec = configSpec(
                store = store,
                default = ::TreeTargetConfig,
                codec = codec,
            ) {
                onMigrated { events.add(it) }
                migrate(from = 0, to = 1) {
                    rename("legacy_title", "title")
                    rename("legacy_limit", "limit")
                    remove("obsolete")
                    transformArray("tags") { it.add(JsonPrimitive("b")) }
                    copy("title", "copiedTitle")
                    move("copiedTitle", "movedTitle")
                    assertTrue(contains("movedTitle"))
                    remove("movedTitle")
                }
                migrate(from = 1, to = 2) {
                    rename("limit", "maxLimit")
                    setIfAbsent("nested.threshold", 0.5)
                    set("maxLimit", (getInt("maxLimit") ?: 0) * 2)
                }
            }

            val handle = ConfigEngine.load(spec)
            assertEquals("World", handle.value.title, codec.formatName)
            assertEquals(50, handle.value.maxLimit, codec.formatName)
            assertEquals(0.75, handle.value.nested.threshold, codec.formatName)
            assertEquals(listOf("a", "b"), handle.value.tags, codec.formatName)
            assertEquals(1, store.writeCount, codec.formatName)
            assertEquals(1, store.backups.size, codec.formatName)
            assertEquals("v0", store.backups.single().first, codec.formatName)
            assertEquals(listOf(ConfigMigrationEvent(0, 2, listOf(0 to 1, 1 to 2), true)), events)
            assertTrue(store.read().decodeToString().contains("./.schemas/app.schema.json"), codec.formatName)

            val reloaded = ConfigEngine.load(spec)
            assertEquals(handle.value, reloaded.value, codec.formatName)
            assertEquals(1, store.writeCount, codec.formatName)
        }

        // Verify TOML version before tables, custom @ConfigVersion field/comment, and explicit version=0
        val tomlStore = FileConfigStore(tempDir.resolve("ordered.toml"))
        ConfigEngine.load(tomlStore, ::TreeTargetConfig, codec = TomlConfigCodec())
        val tomlText = tempDir.resolve("ordered.toml").readText()
        assertTrue(tomlText.indexOf("configVersion") in 0 until tomlText.indexOf("[nested]"))

        val customStore = InMemoryConfigStore()
        ConfigEngine.load(
            customStore,
            { CustomVersionFieldConfig(enabled = false) },
            codec = TomlConfigCodec(),
            comments = CommentMode.INLINE_ONLY,
        )
        assertEquals(2, TomlConfigCodec().parseDocument(customStore.read())["schemaVersion"]?.jsonPrimitive?.int)
        assertTrue(customStore.read().decodeToString().contains("Custom version notice"))

        val zeroStore = InMemoryConfigStore("""{"configVersion":null,"greeting":"from-null"}""".encodeToByteArray())
        val zeroHandle = ConfigEngine.load(zeroStore, ::ExplicitZeroConfig)
        assertEquals("from-null", zeroHandle.value.greeting)
        assertEquals(0, zeroStore.writeCount)
    }

    @Test
    fun `typed rename, format switch, multi-generation chain, and cleanup archive old files and schemas`() {
        val v0Path = tempDir.resolve("legacy-v0.json")
        val v0SchemaPath = tempDir.resolve(".schemas/legacy-v0.schema.json")
        val v1Path = tempDir.resolve("legacy-v1.jsonc")
        val v2Path = tempDir.resolve("modern.toml")
        val backupDir = tempDir.resolve(".backups")

        val v0Store = FileConfigStore(v0Path)
        val v1Store = FileConfigStore(v1Path)
        val v2Store = FileConfigStore(v2Path)

        // Seed v0 file and its companion schema file on disk
        val initialV0Bytes = """{"old_host":"play.old.net","serverPort":19132}""".encodeToByteArray()
        v0Store.writeAtomically(initialV0Bytes)
        v0Store.writeSchema(".schemas", null, """{"title":"LegacyV0"}""".encodeToByteArray())

        val legacyV0WithDsl = legacyConfigSpec<LegacyV0Config>(v0Store, codec = JsonConfigCodec(), version = 1) {
            migrate(0, 1) { rename("old_host", "serverHost") }
        }
        val legacyV1Chained = legacyConfigSpec<LegacyV1Config>(v1Store, codec = JsoncConfigCodec()) {
            from(legacyV0WithDsl) { v0 -> LegacyV1Config(host = v0.serverHost, port = v0.serverPort) }
        }
        val events = mutableListOf<ConfigMigrationEvent>()
        val modernV2 = configSpec(v2Store, ::ModernV2Config, codec = TomlConfigCodec()) {
            onMigrated { events.add(it) }
            from(legacyV1Chained) { v1 -> ModernV2Config(address = "${v1.host}:${v1.port}") }
        }

        val handle = ConfigEngine.load(modernV2)

        assertEquals(ModernV2Config(address = "play.old.net:19132"), handle.value)
        assertTrue(v2Path.exists())
        assertTrue(tempDir.resolve(".schemas/modern.schema.json").exists())
        assertFalse(v0Path.exists())
        assertFalse(v0SchemaPath.exists())
        assertFalse(v1Path.exists())
        assertContentEquals(initialV0Bytes, backupDir.resolve("legacy-v0.json.v0.bak").readBytes())
        assertEquals("""{"title":"LegacyV0"}""", backupDir.resolve("legacy-v0.schema.json.v0.bak").readText())
        assertEquals(
            listOf(ConfigMigrationEvent(0, 2, listOf(0 to 1, 1 to 1, 1 to 2), true)),
            events,
        )

        // Latest -> oldest: if modern.toml exists, even restoring stale v0 file does NOT overwrite modern.toml
        v0Store.writeAtomically("""{"serverHost":"stale.net","serverPort":1111}""".encodeToByteArray())
        val reloaded = ConfigEngine.load(modernV2)
        assertEquals("play.old.net:19132", reloaded.value.address)
    }

    @Test
    fun `same-store typed upgrade and pure identity rename work without deleting active store or schema`() {
        val samePath = tempDir.resolve("mymod.json")
        val sameStore = FileConfigStore(samePath)
        sameStore.writeAtomically("""{"serverHost":"same.local","serverPort":25577}""".encodeToByteArray())
        sameStore.writeSchema(".schemas", null, """{"title":"Existing"}""".encodeToByteArray())

        val oldSameSpec = legacyConfigSpec<LegacyV0Config>(sameStore)
        val newSameSpec = configSpec(sameStore, ::ModernV2Config) {
            from(oldSameSpec) { old -> ModernV2Config(address = "${old.serverHost}:${old.serverPort}") }
        }

        val sameHandle = ConfigEngine.load(newSameSpec)
        assertEquals("same.local:25577", sameHandle.value.address)
        assertTrue(samePath.exists())
        assertTrue(tempDir.resolve(".schemas/mymod.schema.json").exists())
        assertTrue(tempDir.resolve(".backups/mymod.json.v0.bak").exists())

        // Identity rename overload: from(ancestor) without transform lambda
        val oldRenameStore = InMemoryConfigStore(
            JsonConfigCodec().encode(PlainConfig.serializer(), PlainConfig(name = "renamed", count = 99)),
            name = "old.json",
        )
        val newRenameStore = InMemoryConfigStore(name = "new.toml")
        val oldRename = legacyConfigSpec<PlainConfig>(oldRenameStore, codec = JsonConfigCodec())
        val newRename = configSpec(newRenameStore, ::PlainConfig, codec = TomlConfigCodec()) {
            from(oldRename)
        }
        val renamedHandle = ConfigEngine.load(newRename)
        assertEquals(PlainConfig(name = "renamed", count = 99), renamedHandle.value)
        assertFalse(oldRenameStore.exists())
    }

    @Test
    fun `typed merge supports 2-file, partial 1-of-2, and 3-file merges with cleanup`() {
        // 2-file full merge
        val commonStore = InMemoryConfigStore(
            JsonConfigCodec().encode(LegacyCommonConfig.serializer(), LegacyCommonConfig("mc.example.com", 40)),
            name = "common.json",
        )
        val clientStore = InMemoryConfigStore(
            JsonConfigCodec().encode(LegacyClientConfig.serializer(), LegacyClientConfig(hudScale = 1.5)),
            name = "client.json",
        )
        val combinedStore = InMemoryConfigStore(name = "combined.toml")

        val commonLegacy = legacyConfigSpec<LegacyCommonConfig>(commonStore)
        val clientLegacy = legacyConfigSpec<LegacyClientConfig>(clientStore)
        val combinedSpec = configSpec(combinedStore, ::CombinedConfig, codec = TomlConfigCodec()) {
            merge(commonLegacy, clientLegacy) { common, client ->
                CombinedConfig(
                    host = common?.host ?: "localhost",
                    maxPlayers = common?.maxPlayers ?: 20,
                    hudScale = client?.hudScale ?: 1.0,
                )
            }
        }

        val merged = ConfigEngine.load(combinedSpec)
        assertEquals(CombinedConfig("mc.example.com", 40, 1.5), merged.value)
        assertFalse(commonStore.exists())
        assertFalse(clientStore.exists())
        assertEquals(1, commonStore.backups.size)
        assertEquals(1, clientStore.backups.size)

        // Partial merge (only 1 of 2 old files exists; absent source passes null)
        val partialCommonStore = InMemoryConfigStore(
            JsonConfigCodec().encode(LegacyCommonConfig.serializer(), LegacyCommonConfig("only-common.net", 12)),
            name = "p-common.json",
        )
        val missingClientStore = InMemoryConfigStore(name = "p-client.json")
        val partialTarget = InMemoryConfigStore(name = "p-combined.json")
        val partialSpec = configSpec(partialTarget, ::CombinedConfig) {
            merge(
                legacyConfigSpec<LegacyCommonConfig>(partialCommonStore),
                legacyConfigSpec<LegacyClientConfig>(missingClientStore),
            ) { common, client ->
                CombinedConfig(
                    host = common?.host ?: "fallback",
                    maxPlayers = common?.maxPlayers ?: 1,
                    hudScale = client?.hudScale ?: 2.0,
                )
            }
        }
        val partialHandle = ConfigEngine.load(partialSpec)
        assertEquals(CombinedConfig("only-common.net", 12, 2.0), partialHandle.value)
        assertFalse(partialCommonStore.exists())
        assertEquals(0, missingClientStore.deleteCount)

        // 3-file merge
        val s1 = InMemoryConfigStore("""{"host":"tri.local","maxPlayers":8}""".encodeToByteArray(), name = "s1.json")
        val s2 = InMemoryConfigStore("""{"hudScale":0.75}""".encodeToByteArray(), name = "s2.json")
        val s3 = InMemoryConfigStore("""{"verbose":true}""".encodeToByteArray(), name = "s3.json")
        val triTarget = InMemoryConfigStore(name = "tri.json")
        val triSpec = configSpec(triTarget, ::CombinedConfig) {
            merge(
                legacyConfigSpec<LegacyCommonConfig>(s1),
                legacyConfigSpec<LegacyClientConfig>(s2),
                legacyConfigSpec<LegacyDebugConfig>(s3),
            ) { a, b, c ->
                CombinedConfig(
                    host = a?.host ?: "localhost",
                    maxPlayers = a?.maxPlayers ?: 20,
                    hudScale = b?.hudScale ?: 1.0,
                    verbose = c?.verbose ?: false,
                )
            }
        }
        val triHandle = ConfigEngine.load(triSpec)
        assertEquals(CombinedConfig("tri.local", 8, 0.75, true), triHandle.value)
        assertFalse(s1.exists())
        assertFalse(s2.exists())
        assertFalse(s3.exists())
    }

    @Test
    fun `typed split distributes shared ancestor across both orders and supports same-filename split`() {
        // Split 1 old file -> 2 brand-new files (load client before common to verify order independence)
        val unifiedStore = InMemoryConfigStore(name = "unified.json")
        ConfigEngine.load(unifiedStore, ::UnifiedLegacyConfig).apply {
            update { UnifiedLegacyConfig("split.net", 64, 1.25, showFps = true) }
            save()
        }
        val commonTarget = InMemoryConfigStore(name = "common.toml")
        val clientTarget = InMemoryConfigStore(name = "client.toml")

        val unifiedLegacy = legacyConfigSpec<UnifiedLegacyConfig>(unifiedStore, version = 1)
        val commonSpec = configSpec(commonTarget, ::SplitCommonConfig, codec = TomlConfigCodec()) {
            backupBeforeMigrate = false
            from(unifiedLegacy) { SplitCommonConfig(it.host, it.maxPlayers) }
        }
        val clientSpec = configSpec(clientTarget, ::SplitClientConfig, codec = TomlConfigCodec()) {
            backupBeforeMigrate = true
            from(unifiedLegacy) { SplitClientConfig(it.hudScale, it.showFps) }
        }

        val loaded = ConfigEngine.loadAll(clientSpec, commonSpec)
        assertEquals(SplitCommonConfig("split.net", 64), loaded[commonSpec].value)
        assertEquals(SplitClientConfig(1.25, true), loaded[clientSpec].value)
        assertFalse(unifiedStore.exists())
        assertEquals(1, unifiedStore.backups.size)
        assertEquals(1, unifiedStore.schemaBackups.size)
        assertEquals(1, unifiedStore.schemaDeleteCount)

        // Same-filename split: mymod.json (v1) -> mymod.json (v2 common) + mymod-client.json (v1 client)
        val sharedPath = tempDir.resolve("mymod.json")
        val sharedStore = FileConfigStore(sharedPath)
        val clientPath = tempDir.resolve("mymod-client.json")
        val clientOnlyStore = FileConfigStore(clientPath)
        sharedStore.writeAtomically("""{"configVersion":1,"host":"keep-name.net","maxPlayers":99,"hudScale":2.0,"showFps":true}""".encodeToByteArray())

        val sameLegacy = legacyConfigSpec<UnifiedLegacyConfig>(sharedStore, version = 1)
        val sameCommon = configSpec(sharedStore, ::SplitCommonConfig) {
            from(sameLegacy) { SplitCommonConfig(it.host, it.maxPlayers) }
        }
        val sameClient = configSpec(clientOnlyStore, ::SplitClientConfig) {
            from(sameLegacy) { SplitClientConfig(it.hudScale, it.showFps) }
        }

        val sameLoaded = ConfigEngine.loadAll(sameCommon, sameClient)
        assertEquals(SplitCommonConfig("keep-name.net", 99), sameLoaded[sameCommon].value)
        assertEquals(SplitClientConfig(2.0, true), sameLoaded[sameClient].value)
        assertTrue(sharedPath.exists())
        assertTrue(clientPath.exists())
        assertTrue(tempDir.resolve(".schemas/mymod.schema.json").exists())
        assertTrue(tempDir.resolve(".backups/mymod.json.v1.bak").exists())
    }

    @Test
    fun `downgrade policies handle newer config versions cleanly`() {
        val futureJson = """{"${'$'}schema":"./s.json","configVersion":5,"host":"future.local","port":9999}""".encodeToByteArray()

        val failStore = InMemoryConfigStore(futureJson)
        val downgradeEx = assertFailsWith<ConfigDowngradeException> {
            ConfigEngine.load(failStore, ::V1SimpleConfig)
        }
        assertEquals(5, downgradeEx.fileVersion)
        assertEquals(1, downgradeEx.supportedVersion)
        assertEquals(0, failStore.writeCount)

        val lenientStore = InMemoryConfigStore(futureJson)
        val lenientHandle = ConfigEngine.load(lenientStore, ::V1SimpleConfig) {
            downgradePolicy = DowngradePolicy.LOAD_LENIENT
        }
        assertEquals(V1SimpleConfig(host = "future.local", port = 9999), lenientHandle.value)
        assertEquals(0, lenientStore.writeCount)

        val resetStore = InMemoryConfigStore(futureJson)
        val resetHandle = ConfigEngine.load(resetStore, ::V1SimpleConfig) {
            downgradePolicy = DowngradePolicy.BACKUP_AND_RESET
        }
        assertEquals(V1SimpleConfig(), resetHandle.value)
        assertEquals(1, resetStore.writeCount)
        assertContentEquals(futureJson, resetStore.backupFor("v5"))
    }

    @Test
    fun `validation and failed migrations abort atomically without touching disk`() {
        listOf(
            """{"configVersion":-1}""",
            """{"configVersion":1.5}""",
            """{"configVersion":"1"}""",
            """{"configVersion":true}""",
            """{"configVersion":{"v":1}}""",
        ).forEach { invalid ->
            assertFailsWith<InvalidConfigVersionException>(invalid) {
                ConfigEngine.load(InMemoryConfigStore(invalid.encodeToByteArray()), ::V1SimpleConfig)
            }
        }

        val missingPathEx = assertFailsWith<MissingMigrationPathException> {
            ConfigEngine.load(InMemoryConfigStore("""{"host":"legacy"}""".encodeToByteArray()), ::V1SimpleConfig)
        }
        assertEquals(0, missingPathEx.fromVersion)
        assertEquals(1, missingPathEx.toVersion)

        // Failing step in a split leaves BOTH old file and target files untouched
        val rawOld = """{"configVersion":1,"host":"legacy","maxPlayers":10,"hudScale":1.0,"showFps":false}""".encodeToByteArray()
        val oldStore = InMemoryConfigStore(rawOld, name = "split-fail.json")
        val targetA = InMemoryConfigStore(name = "a.json")
        val targetB = InMemoryConfigStore(name = "b.json")
        val oldSpec = legacyConfigSpec<UnifiedLegacyConfig>(oldStore)
        val specA = configSpec(targetA, ::SplitCommonConfig) {
            from(oldSpec) { SplitCommonConfig(it.host, it.maxPlayers) }
        }
        val specB = configSpec(targetB, ::SplitClientConfig) {
            from(oldSpec) { error("split failure") }
        }

        assertFailsWith<ConfigMigrationStepException> {
            ConfigEngine.loadAll(specA, specB)
        }
        assertTrue(oldStore.exists())
        assertContentEquals(rawOld, oldStore.read())
        assertTrue(oldStore.backups.isEmpty())
        assertFalse(targetA.exists())
        assertFalse(targetB.exists())

        // Spec & engine validation checks
        assertFailsWith<IllegalArgumentException> {
            ConfigEngine.load(InMemoryConfigStore(), ::V1SimpleConfig, version = 99)
        }
        assertFailsWith<IllegalArgumentException> {
            ConfigEngine.load(InMemoryConfigStore(), ::CollidingVersionFieldConfig)
        }
        assertFailsWith<IllegalArgumentException> {
            ConfigEngine.load(InMemoryConfigStore(), ::PlainConfig) { migrate(0, 1) {} }
        }
        assertFailsWith<IllegalArgumentException> {
            ConfigEngine.load(InMemoryConfigStore(), ::V1SimpleConfig) { migrate(0, 2) {} }
        }
        assertFailsWith<IllegalArgumentException> {
            val sharedStore = InMemoryConfigStore()
            val badAncestor = legacyConfigSpec<V1SimpleConfig>(sharedStore)
            configSpec(sharedStore, ::V1SimpleConfig) { from(badAncestor) }
        }
        assertFailsWith<IllegalArgumentException> {
            val dupStore = InMemoryConfigStore()
            ConfigEngine.loadAll(
                configSpec(dupStore, ::PlainConfig),
                configSpec(dupStore, ::V1SimpleConfig),
            )
        }
        assertFailsWith<UnsupportedOperationException> {
            val nonDocCodec = object : ConfigCodec {
                override val formatName: String = "custom"
                override fun <T> encode(serializer: SerializationStrategy<T>, value: T, options: EncodeOptions) =
                    ByteArray(0)
                override fun <T> decode(deserializer: DeserializationStrategy<T>, bytes: ByteArray): T =
                    error("unused")
            }
            ConfigEngine.load(InMemoryConfigStore(), ::V1SimpleConfig, codec = nonDocCodec)
        }
        assertFalse(configSpec(InMemoryConfigStore(), ::PlainConfig) { backupBeforeMigrate = false }.backupBeforeMigrate)
    }
}
