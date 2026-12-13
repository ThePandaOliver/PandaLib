package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.ConfigManager
import dev.pandasystems.pandalib.config.codecs.ConfigComment
import dev.pandasystems.pandalib.config.codecs.DocumentConfigCodec
import dev.pandasystems.pandalib.config.codecs.Json5ConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsonConfigCodec
import dev.pandasystems.pandalib.config.codecs.JsoncConfigCodec
import dev.pandasystems.pandalib.config.codecs.TomlConfigCodec
import dev.pandasystems.pandalib.config.codecs.YamlConfigCodec
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable
private data class CodecV2Intermediate(
    val title: String = "default",
    val limit: Int = 10,
)

@Serializable
private data class CodecNestedSection(
    @ConfigComment("Nested threshold value")
    val threshold: Double = 0.5,
)

@Serializable
@ConfigVersion(3)
private data class CodecTargetConfig(
    @ConfigComment("Display title")
    val title: String = "default",
    val maxLimit: Int = 10,
    val nested: CodecNestedSection = CodecNestedSection(),
)

class ConfigVersioningCodecTest {
    private val allCodecs: List<DocumentConfigCodec> = listOf(
        JsonConfigCodec(),
        JsoncConfigCodec(),
        Json5ConfigCodec(),
        TomlConfigCodec(),
        YamlConfigCodec(),
    )

    @Test
    fun `version field and comments emit cleanly across all codecs and TOML places version before tables`() {
        allCodecs.forEach { codec ->
            val store = InMemoryConfigStore()
            val handle = ConfigManager.load(
                store = store,
                default = { CodecTargetConfig(title = "hello", maxLimit = 42) },
                codec = codec,
            )

            assertEquals(3, handle.version, codec.formatName)
            val text = store.read().decodeToString()
            assertTrue(text.contains("configVersion"), codec.formatName)

            if (codec.formatName != "json") {
                assertTrue(text.contains(DEFAULT_CONFIG_VERSION_COMMENT), codec.formatName)
                assertTrue(text.contains("Display title"), codec.formatName)
                assertTrue(text.contains("Nested threshold value"), codec.formatName)
            }

            if (codec.formatName == "toml") {
                val versionIndex = text.indexOf("configVersion")
                val tableIndex = text.indexOf("[nested]")
                assertTrue(versionIndex in 0 until tableIndex, "TOML version should precede [nested]:\n$text")
            }

            val reloaded = ConfigManager.load(
                store = store,
                default = { CodecTargetConfig() },
                codec = codec,
            )
            assertEquals(1, store.writeCount, codec.formatName)
            assertEquals(handle.value, reloaded.value, codec.formatName)
        }
    }

    @Test
    fun `full v0 to v1 to v2 to v3 migration succeeds on every codec`() {
        val unversionedDocuments = mapOf(
            "json" to """{"legacy_title":"World","legacy_limit":25,"obsolete":true,"nested":{"threshold":0.75}}""",
            "jsonc" to """
                {
                  // legacy comment
                  "legacy_title": "World",
                  "legacy_limit": 25,
                  "obsolete": true,
                  "nested": { "threshold": 0.75, },
                }
            """.trimIndent(),
            "json5" to """
                {
                  // JSON5 legacy file with extra unknown field
                  legacy_title: 'World',
                  legacy_limit: 25,
                  obsolete: true,
                  nested: { threshold: .75, },
                }
            """.trimIndent(),
            "toml" to """
                legacy_title = "World"
                legacy_limit = 25
                obsolete = true

                [nested]
                threshold = 0.75
            """.trimIndent(),
            "yaml" to """
                legacy_title: World
                legacy_limit: 25
                obsolete: true
                nested:
                  threshold: 0.75
            """.trimIndent(),
        )

        val migrations = configMigrations {
            migrate(from = 0, to = 1) {
                rename("legacy_title", "title")
                rename("legacy_limit", "limit")
                remove("obsolete")
            }
            migrateTyped<CodecV2Intermediate, CodecV2Intermediate>(from = 1, to = 2) { v1 ->
                v1.copy(limit = v1.limit * 2)
            }
            migrate(from = 2, to = 3) {
                rename("limit", "maxLimit")
                setIfAbsent("nested.threshold", 0.75)
            }
        }

        allCodecs.forEach { codec ->
            val raw = unversionedDocuments.getValue(codec.formatName).encodeToByteArray()
            val store = InMemoryConfigStore(raw)

            val handle = ConfigManager.load(
                store = store,
                default = { CodecTargetConfig() },
                codec = codec,
                migrations = migrations,
            )

            assertEquals(
                CodecTargetConfig(
                    title = "World",
                    maxLimit = 50,
                    nested = CodecNestedSection(threshold = 0.75),
                ),
                handle.value,
                codec.formatName,
            )
            assertEquals(1, store.writeCount, codec.formatName)
            assertEquals(1, store.backups.size, codec.formatName)

            val reloaded = ConfigManager.load(
                store = store,
                default = { CodecTargetConfig() },
                codec = codec,
                migrations = migrations,
            )
            assertEquals(handle.value, reloaded.value, codec.formatName)
            assertEquals(1, store.writeCount, codec.formatName)
        }
    }
}
