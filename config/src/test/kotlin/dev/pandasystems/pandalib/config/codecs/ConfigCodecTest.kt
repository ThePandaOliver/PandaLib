package dev.pandasystems.pandalib.config.codecs

import dev.pandasystems.pandalib.config.ConfigManager
import dev.pandasystems.pandalib.config.schema.CommentMode
import dev.pandasystems.pandalib.config.schema.ConfigSchema
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*
import kotlin.test.*

@Serializable
private data class CodecNested(
    @ConfigComment("Nested setting", "second comment line")
    val enabled: Boolean = false,
)

@Serializable
private data class CodecConfig(
    @ConfigComment("Top-level setting")
    val label: String = "default",
    val optionalNote: String? = null,
    val nested: CodecNested = CodecNested(),
)

class ConfigCodecTest {
    private val allCodecs: List<ConfigCodec> = listOf(
        JsonConfigCodec(),
        JsoncConfigCodec(),
        Json5ConfigCodec(),
        TomlConfigCodec(),
        YamlConfigCodec(),
    )

    @Test
    fun `all codecs round trip values apply defaults decode comments and ignore unknown keys`() {
        val value = CodecConfig(label = "custom", nested = CodecNested(enabled = true))
        val commentedDocs = mapOf(
            "json" to """{"${'$'}schema":"./s.json","label":"custom","extra":"ignored"}""",
            "jsonc" to """{// user comment
                "${'$'}schema": "./s.json",
                "label": "custom",
                "extra": "ignored",
            }""",
            "json5" to """{// user comment
                ${'$'}schema: './s.json',
                label: 'custom',
                extra: 'ignored',
            }""",
            "toml" to "#:schema ./s.json\n# user comment\nlabel = \"custom\"\nextra = \"ignored\"",
            "yaml" to "# yaml-language-server: \$schema=./s.json\n# user comment\nlabel: custom\nextra: ignored",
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
    fun `CommentMode controls inline comments and schema descriptions across codecs`() {
        val commentCodecs = listOf(
            JsoncConfigCodec(),
            Json5ConfigCodec(),
            TomlConfigCodec(),
            YamlConfigCodec(),
        )

        commentCodecs.forEach { codec ->
            val autoWithSchema = InMemoryConfigStore()
            ConfigManager.load(autoWithSchema, default = { CodecConfig() }, codec = codec)
            val autoText = autoWithSchema.read().decodeToString()
            val autoSchema = autoWithSchema.schemaContent!!.decodeToString()
            assertFalse(autoText.contains("Top-level setting"), "${codec.formatName} AUTO with schema should omit inline")
            assertTrue(autoSchema.contains("Top-level setting"), "${codec.formatName} AUTO with schema should describe")

            val autoWithoutSchema = InMemoryConfigStore()
            ConfigManager.load(
                autoWithoutSchema,
                default = { CodecConfig() },
                codec = codec,
                schema = ConfigSchema.Disabled,
            )
            val inlineText = autoWithoutSchema.read().decodeToString()
            assertTrue(inlineText.contains("Top-level setting"), "${codec.formatName} AUTO without schema")
            assertTrue(inlineText.contains("Nested setting"), "${codec.formatName} AUTO without schema")
            assertTrue(inlineText.contains("second comment line"), "${codec.formatName} AUTO without schema")

            val bothStore = InMemoryConfigStore()
            ConfigManager.load(
                bothStore,
                default = { CodecConfig() },
                codec = codec,
                comments = CommentMode.BOTH,
            )
            assertTrue(bothStore.read().decodeToString().contains("Top-level setting"), codec.formatName)
            assertTrue(bothStore.schemaContent!!.decodeToString().contains("Top-level setting"), codec.formatName)

            val schemaOnlyNoSchema = InMemoryConfigStore()
            ConfigManager.load(
                schemaOnlyNoSchema,
                default = { CodecConfig() },
                codec = codec,
                schema = ConfigSchema.Disabled,
                comments = CommentMode.SCHEMA_ONLY,
            )
            assertFalse(schemaOnlyNoSchema.read().decodeToString().contains("Top-level setting"), codec.formatName)

            val inlineOnlyWithSchema = InMemoryConfigStore()
            ConfigManager.load(
                inlineOnlyWithSchema,
                default = { CodecConfig() },
                codec = codec,
                comments = CommentMode.INLINE_ONLY,
            )
            assertTrue(inlineOnlyWithSchema.read().decodeToString().contains("Top-level setting"), codec.formatName)
            assertFalse(
                inlineOnlyWithSchema.schemaContent!!.decodeToString().contains("Top-level setting"),
                codec.formatName,
            )
        }
    }

    @Test
    fun `Json5Parser parses full JSON5 syntax and rejects invalid inputs`() {
        val text = """
            // Leading line comment
            {
              /* Block comment */
              unquotedKey: 'single-quoted',
              ${'$'}dollar_key: "line1\nline2\t\x41\u0042\v\0",
              continued: 'hello \
            world',
              \u0061bc: true,
              flagFalse: false,
              nothing: null,
              hexPositive: 0x2A,
              hexNegative: -0x10,
              leadingDot: .5,
              trailingDot: 5.,
              signedExp: +1.5e2,
              posInf: Infinity,
              negInf: -Infinity,
              notANumber: NaN,
              items: [1, -2, { nested: 'ok', },],
            }
        """.trimIndent()

        val root = Json5Parser.parseObject(text)

        assertEquals("single-quoted", (root["unquotedKey"] as JsonPrimitive).content)
        assertEquals("line1\nline2\tAB\u000B\u0000", (root["\$dollar_key"] as JsonPrimitive).content)
        assertEquals("hello world", (root["continued"] as JsonPrimitive).content)
        assertEquals(true, (root["abc"] as JsonPrimitive).boolean)
        assertEquals(false, (root["flagFalse"] as JsonPrimitive).boolean)
        assertEquals(JsonNull, root["nothing"])
        assertEquals(42L, (root["hexPositive"] as JsonPrimitive).long)
        assertEquals(-16L, (root["hexNegative"] as JsonPrimitive).long)
        assertEquals(0.5, (root["leadingDot"] as JsonPrimitive).double)
        assertEquals(5.0, (root["trailingDot"] as JsonPrimitive).double)
        assertEquals(150.0, (root["signedExp"] as JsonPrimitive).double)
        assertEquals(Double.POSITIVE_INFINITY, (root["posInf"] as JsonPrimitive).double)
        assertEquals(Double.NEGATIVE_INFINITY, (root["negInf"] as JsonPrimitive).double)
        assertTrue((root["notANumber"] as JsonPrimitive).double.isNaN())

        val items = root["items"] as JsonArray
        assertEquals(3, items.size)
        assertEquals("ok", ((items[2] as JsonObject)["nested"] as JsonPrimitive).content)

        val invalidInputs = listOf(
            "",
            "{ a: 1 } extra",
            "{ a: 'unterminated }",
            "{ a: 'bad\\01' }",
            "{ a: 01 }",
            "{ a: trueish }",
            "/* unterminated",
            "[1, 2]",
        )
        invalidInputs.forEach { input ->
            assertFailsWith<SerializationException>("Expected failure for: $input") {
                Json5Parser.parseObject(input)
            }
        }
    }

    @Test
    fun `JsonConfigCodec omits explicit nulls and encodes defaults`() {
        val text = JsonConfigCodec().encode(CodecConfig.serializer(), CodecConfig()).decodeToString()

        assertTrue(text.contains("\"label\""))
        assertFalse(text.contains("optionalNote"))
    }
}
