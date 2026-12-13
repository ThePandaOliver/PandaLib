package dev.pandasystems.pandalib.config.schema

import dev.pandasystems.pandalib.config.ConfigManager
import dev.pandasystems.pandalib.config.codecs.*
import dev.pandasystems.pandalib.config.migration.ConfigVersion
import dev.pandasystems.pandalib.config.migration.DEFAULT_CONFIG_VERSION_COMMENT
import dev.pandasystems.pandalib.config.store.InMemoryConfigStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.*
import kotlin.test.*

private enum class SchemaMode {
    FAST,
    @SerialName("super_accurate")
    ACCURATE,
}

@JvmInline
@Serializable
private value class ServerPort(val value: Int)

@Serializable
@ConfigComment("Class-level nested comment")
private data class SchemaNested(
    val host: String = "localhost",
    val port: ServerPort = ServerPort(25565),
)

@Serializable
private data class RecursiveNode(
    val name: String = "root",
    val next: RecursiveNode? = null,
)

@Serializable
@ConfigVersion(2)
@ConfigComment("Root configuration description")
private data class RichSchemaConfig(
    @ConfigComment("Required API key")
    val apiKey: String,
    @ConfigComment("Byte value")
    val smallByte: Byte = 1,
    val shortVal: Short = 2,
    val count: Int = 10,
    val bigLong: Long = 100L,
    val ratio: Double = 0.5,
    val letter: Char = 'A',
    val enabled: Boolean = true,
    val unsignedByte: UByte = 10u,
    val unsignedInt: UInt = 3_000_000_000u,
    val unsignedLong: ULong = 10_000_000_000_000_000_000uL,
    val mode: SchemaMode = SchemaMode.FAST,
    val nullableMode: SchemaMode? = null,
    @SerialName("tag_set")
    val tags: Set<String> = emptySet(),
    val modeCounts: Map<SchemaMode, Int> = emptyMap(),
    val nested: SchemaNested = SchemaNested(),
    val chain: RecursiveNode? = null,
    val nanValue: Double = 1.0,
)

@Serializable
private data class NonFiniteDefaultConfig(
    val bad: Double = Double.NaN,
    val name: String = "ok",
)

@Serializable
private data class EvolvingV1Config(
    @ConfigComment("Server host")
    val host: String = "localhost",
)

@Serializable
private data class EvolvingV2Config(
    @ConfigComment("Server host")
    val host: String = "localhost",
    @ConfigComment("New option added in mod update")
    val newFeatureEnabled: Boolean = true,
)

class ConfigSchemaTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `JsonSchemaGenerator produces Draft-07 schema for rich Kotlin types and guards NaN defaults`() {
        val store = InMemoryConfigStore(name = "rich.json")
        ConfigManager.load(
            store = store,
            default = { RichSchemaConfig(apiKey = "secret") },
            codec = JsonConfigCodec(),
        )

        val schema = json.parseToJsonElement(store.schemaContent!!.decodeToString()).jsonObject
        assertEquals("http://json-schema.org/draft-07/schema#", schema["\$schema"]?.jsonPrimitive?.content)
        assertEquals("RichSchemaConfig", schema["title"]?.jsonPrimitive?.content)
        assertEquals("Root configuration description", schema["description"]?.jsonPrimitive?.content)
        assertEquals(false, schema["additionalProperties"]?.jsonPrimitive?.boolean)

        val required = schema["required"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("apiKey"), required)

        val props = schema["properties"]!!.jsonObject
        assertEquals("string", props["\$schema"]!!.jsonObject["type"]!!.jsonPrimitive.content)

        val versionProp = props["configVersion"]!!.jsonObject
        assertEquals("integer", versionProp["type"]!!.jsonPrimitive.content)
        assertEquals(2, versionProp["const"]!!.jsonPrimitive.int)
        assertEquals(DEFAULT_CONFIG_VERSION_COMMENT, versionProp["description"]!!.jsonPrimitive.content)

        assertEquals(-128, props["smallByte"]!!.jsonObject["minimum"]!!.jsonPrimitive.int)
        assertEquals(127, props["smallByte"]!!.jsonObject["maximum"]!!.jsonPrimitive.int)
        assertEquals(0, props["unsignedByte"]!!.jsonObject["minimum"]!!.jsonPrimitive.int)
        assertEquals(255, props["unsignedByte"]!!.jsonObject["maximum"]!!.jsonPrimitive.int)
        assertEquals("18446744073709551615", props["unsignedLong"]!!.jsonObject["maximum"]!!.jsonPrimitive.content)
        assertEquals(1, props["letter"]!!.jsonObject["minLength"]!!.jsonPrimitive.int)
        assertEquals(1, props["letter"]!!.jsonObject["maxLength"]!!.jsonPrimitive.int)

        val modeEnum = props["mode"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("FAST", "super_accurate"), modeEnum)

        val nullableMode = props["nullableMode"]!!.jsonObject
        assertEquals(
            listOf("string", "null"),
            nullableMode["type"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        assertTrue(JsonNull in nullableMode["enum"]!!.jsonArray)

        val tagsSchema = props["tag_set"]!!.jsonObject
        assertEquals("array", tagsSchema["type"]!!.jsonPrimitive.content)
        assertEquals(true, tagsSchema["uniqueItems"]!!.jsonPrimitive.boolean)

        val mapSchema = props["modeCounts"]!!.jsonObject
        assertTrue("propertyNames" in mapSchema)

        val nestedSchema = props["nested"]!!.jsonObject
        assertEquals("Class-level nested comment", nestedSchema["description"]!!.jsonPrimitive.content)
        assertEquals(
            "integer",
            nestedSchema["properties"]!!.jsonObject["port"]!!.jsonObject["type"]!!.jsonPrimitive.content,
        )

        val chainSchema = props["chain"]!!.jsonObject
        assertTrue("anyOf" in chainSchema)
        val definitions = schema["definitions"]!!.jsonObject
        assertTrue(definitions.keys.any { it.endsWith("RecursiveNode") })

        val nanStore = InMemoryConfigStore()
        ConfigManager.load(nanStore, default = { NonFiniteDefaultConfig() }, codec = Json5ConfigCodec())
        val nanSchema = json.parseToJsonElement(nanStore.schemaContent!!.decodeToString()).jsonObject
        assertFalse("default" in nanSchema["properties"]!!.jsonObject["bad"]!!.jsonObject)
    }

    @Test
    fun `all codecs emit format-appropriate schema references for Local Remote and Disabled`() {
        val allCodecs: List<ConfigCodec> = listOf(
            JsonConfigCodec(),
            JsoncConfigCodec(),
            Json5ConfigCodec(),
            TomlConfigCodec(),
            YamlConfigCodec(),
        )

        allCodecs.forEach { codec ->
            val localStore = InMemoryConfigStore(name = "mod.${codec.formatName}")
            val localHandle = ConfigManager.load(
                store = localStore,
                default = { EvolvingV1Config() },
                codec = codec,
                schema = ConfigSchema.Local(
                    directory = "schemas",
                    fileName = "custom.schema.json",
                    title = "Custom Mod Config",
                ),
            )
            assertEquals("./schemas/custom.schema.json", localHandle.schemaReference)
            val localText = localStore.read().decodeToString()
            val localSchema = json.parseToJsonElement(localStore.schemaContent!!.decodeToString()).jsonObject
            assertEquals("Custom Mod Config", localSchema["title"]!!.jsonPrimitive.content)

            when (codec.formatName) {
                "json", "jsonc", "json5" -> {
                    assertTrue(localText.contains("./schemas/custom.schema.json"), codec.formatName)
                    assertTrue("\$schema" in localSchema["properties"]!!.jsonObject, codec.formatName)
                }
                "toml" -> {
                    assertTrue(localText.startsWith("#:schema ./schemas/custom.schema.json\n"))
                    assertFalse("\$schema" in localSchema["properties"]!!.jsonObject)
                }
                "yaml" -> {
                    assertTrue(localText.startsWith("# yaml-language-server: \$schema=./schemas/custom.schema.json\n"))
                    assertFalse("\$schema" in localSchema["properties"]!!.jsonObject)
                }
            }

            val remoteStore = InMemoryConfigStore()
            val remoteHandle = ConfigManager.load(
                store = remoteStore,
                default = { EvolvingV1Config() },
                codec = codec,
                schema = ConfigSchema.Remote("https://example.com/mod.schema.json"),
            )
            assertEquals("https://example.com/mod.schema.json", remoteHandle.schemaReference)
            assertNull(remoteStore.schemaContent)
            assertTrue(remoteStore.read().decodeToString().contains("https://example.com/mod.schema.json"))

            val disabledStore = InMemoryConfigStore()
            val disabledHandle = ConfigManager.load(
                store = disabledStore,
                default = { EvolvingV1Config() },
                codec = codec,
                schema = ConfigSchema.Disabled,
            )
            assertNull(disabledHandle.schemaReference)
            assertNull(disabledStore.schemaContent)
            assertFalse(disabledStore.read().decodeToString().contains("\$schema"))
        }
    }

    @Test
    fun `updating config class updates local schema without rewriting user config file`() {
        val userCommentedYaml = """
            # My personal server settings - do not touch!
            host: play.myserver.net
        """.trimIndent().encodeToByteArray()

        val store = InMemoryConfigStore(initialContent = userCommentedYaml, name = "server.yaml")

        val handle = ConfigManager.load(
            store = store,
            default = { EvolvingV2Config() },
            codec = YamlConfigCodec(),
        )

        assertEquals("play.myserver.net", handle.value.host)
        assertEquals(true, handle.value.newFeatureEnabled)
        assertEquals(0, store.writeCount)
        assertContentEquals(userCommentedYaml, store.read())

        val schema = json.parseToJsonElement(store.schemaContent!!.decodeToString()).jsonObject
        val newFeatureProp = schema["properties"]!!.jsonObject["newFeatureEnabled"]?.jsonObject
        assertNotNull(newFeatureProp)
        assertEquals("New option added in mod update", newFeatureProp["description"]?.jsonPrimitive?.content)
        assertEquals(true, newFeatureProp["default"]?.jsonPrimitive?.boolean)
    }

    @Test
    fun `non-class root serializes and generates schema without injecting header properties`() {
        val store = InMemoryConfigStore(name = "list.json")
        val handle = ConfigManager.load(
            store = store,
            default = { listOf("alpha", "beta") },
            codec = JsonConfigCodec(),
            serializer = ListSerializer(String.serializer()),
        )

        assertEquals(listOf("alpha", "beta"), handle.value)
        val schema = json.parseToJsonElement(store.schemaContent!!.decodeToString()).jsonObject
        assertEquals("array", schema["type"]?.jsonPrimitive?.content)
        val decoded = JsonConfigCodec().decode(ListSerializer(String.serializer()), store.read())
        assertEquals(listOf("alpha", "beta"), decoded)
    }
}
