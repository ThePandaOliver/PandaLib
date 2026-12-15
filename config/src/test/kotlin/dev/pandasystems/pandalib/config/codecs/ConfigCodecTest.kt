package dev.pandasystems.pandalib.config.codecs

import com.charleskorn.kaml.YamlComment
import dev.eav.tomlkt.TomlComment
import dev.pandasystems.pandalib.config.ConfigEngine
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private data class CodecNested(
    val enabled: Boolean = false,
)

@Serializable
private data class CodecConfig(
    val label: String = "default",
    val optionalNote: String? = null,
    val nested: CodecNested = CodecNested(),
)

@Serializable
private data class NativeTomlCommentConfig(
    @TomlComment("Native TOML comment")
    val port: Int = 25565,
)

@Serializable
private data class NativeYamlCommentConfig(
    @YamlComment("Native YAML comment", "second YAML line")
    val enabled: Boolean = true,
)

class ConfigCodecTest {
    private val allCodecs: List<ConfigCodec> = listOf(
        JsonConfigCodec(),
        JsoncConfigCodec(),
        TomlConfigCodec(),
        YamlConfigCodec(),
    )

    @Test
    fun `all codecs round trip values apply defaults decode comments and ignore unknown keys`() {
        val value = CodecConfig(label = "custom", nested = CodecNested(enabled = true))
        val commentedDocs = mapOf(
            "json" to """{"label":"custom","extra":"ignored"}""",
            "jsonc" to """{// user comment
                "label": "custom",
                "extra": "ignored",
            }""",
            "toml" to "# user comment\nlabel = \"custom\"\nextra = \"ignored\"",
            "yaml" to "# user comment\nlabel: custom\nextra: ignored",
        )

        allCodecs.forEach { codec ->
            val encoded = codec.encode(CodecConfig.serializer(), value)
            assertEquals(value, codec.decode(CodecConfig.serializer(), encoded), codec.formatName)

            val decoded = codec.decode(
                CodecConfig.serializer(),
                commentedDocs.getValue(codec.formatName).encodeToByteArray(),
            )
            assertEquals(CodecConfig(label = "custom"), decoded, codec.formatName)
        }
    }

    @Test
    fun `native serializer comments emit inline for TOML and YAML`() {
        val tomlStore = InMemoryConfigStore()
        ConfigEngine.load(tomlStore, ::NativeTomlCommentConfig, codec = TomlConfigCodec())
        assertTrue(tomlStore.read().decodeToString().contains("# Native TOML comment"))

        val yamlStore = InMemoryConfigStore()
        ConfigEngine.load(yamlStore, ::NativeYamlCommentConfig, codec = YamlConfigCodec())
        val yamlText = yamlStore.read().decodeToString()
        assertTrue(yamlText.contains("# Native YAML comment"))
        assertTrue(yamlText.contains("# second YAML line"))
    }

    @Test
    fun `json and jsonc codecs omit explicit nulls and encode defaults`() {
        listOf(JsonConfigCodec(), JsoncConfigCodec()).forEach { codec ->
            val text = codec.encode(CodecConfig.serializer(), CodecConfig()).decodeToString()

            assertTrue(text.contains("\"label\""), codec.formatName)
            assertFalse(text.contains("optionalNote"), codec.formatName)
        }
    }
}
