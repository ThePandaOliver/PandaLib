package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable
private data class CommentedNestedConfig(
    @ConfigComment("Nested setting", "second comment line")
    val enabled: Boolean = false,
)

@Serializable
private data class CommentedConfig(
    @ConfigComment("Top-level setting")
    val label: String = "default",
    val nested: CommentedNestedConfig = CommentedNestedConfig(),
)

class AdditionalConfigCodecTest {
    private val codecs = listOf(
        JsoncConfigCodec(),
        Json5ConfigCodec(),
        TomlConfigCodec(),
        YamlConfigCodec(),
    )

    @Test
    fun `all codecs round trip values and emit comments`() {
        val value = CommentedConfig(label = "custom", nested = CommentedNestedConfig(enabled = true))

        codecs.forEach { codec ->
            val encoded = codec.encode(CommentedConfig.serializer(), value)
            val text = encoded.decodeToString()

            assertEquals(value, codec.decode(CommentedConfig.serializer(), encoded), codec.formatName)
            assertTrue(text.contains("Top-level setting"), codec.formatName)
            assertTrue(text.contains("Nested setting"), codec.formatName)
            assertTrue(text.contains("second comment line"), codec.formatName)
        }
    }

    @Test
    fun `all codecs use defaults for missing fields`() {
        val documents = mapOf(
            "jsonc" to """{"label":"custom"}""",
            "json5" to """{ label: 'custom' }""",
            "toml" to "label = \"custom\"",
            "yaml" to "label: custom",
        )

        codecs.forEach { codec ->
            val decoded = codec.decode(CommentedConfig.serializer(), documents.getValue(codec.formatName).encodeToByteArray())

            assertEquals(CommentedConfig(label = "custom"), decoded, codec.formatName)
        }
    }

    @Test
    fun `all codecs decode documents containing comments`() {
        val documents = mapOf(
            "jsonc" to """{// config note
                "label":"custom",
            }""",
            "json5" to """{// config note
                label: 'custom',
            }""",
            "toml" to "# config note\nlabel = \"custom\"",
            "yaml" to "# config note\nlabel: custom",
        )

        codecs.forEach { codec ->
            val decoded = codec.decode(CommentedConfig.serializer(), documents.getValue(codec.formatName).encodeToByteArray())

            assertEquals("custom", decoded.label, codec.formatName)
        }
    }

    @Test
    fun `codecs with unknown key support ignore extra fields`() {
        val codecsWithUnknownKeySupport = listOf(JsoncConfigCodec(), TomlConfigCodec(), YamlConfigCodec())
        val documents = mapOf(
            "jsonc" to """{"label":"custom","unknown":"ignored"}""",
            "toml" to "label = \"custom\"\nunknown = \"ignored\"",
            "yaml" to "label: custom\nunknown: ignored",
        )

        codecsWithUnknownKeySupport.forEach { codec ->
            val decoded = codec.decode(CommentedConfig.serializer(), documents.getValue(codec.formatName).encodeToByteArray())

            assertEquals("custom", decoded.label, codec.formatName)
        }
    }
}