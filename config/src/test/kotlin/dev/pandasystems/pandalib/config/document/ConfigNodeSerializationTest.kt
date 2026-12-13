package dev.pandasystems.pandalib.config.document

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private enum class NodeTestMode {
    FAST,
    ACCURATE,
}

@JvmInline
@Serializable
private value class PortNumber(val value: Int)

@Serializable
private data class NestedNodeConfig(
    val host: String = "localhost",
    val port: PortNumber = PortNumber(25565),
)

@Serializable
private data class RichNodeConfig(
    val byteVal: Byte = 1,
    val shortVal: Short = 2,
    val intVal: Int = 3,
    val longVal: Long = 4L,
    val floatVal: Float = 1.5f,
    val doubleVal: Double = 2.5,
    val boolVal: Boolean = true,
    val charVal: Char = 'Z',
    val textVal: String = "hello",
    val mode: NodeTestMode = NodeTestMode.FAST,
    val nullableWithNonNullDefault: String? = "present",
    val unsignedVal: UInt = 3_000_000_000u,
    val unsignedLongVal: ULong = 10_000_000_000_000_000_000uL,
    val nested: NestedNodeConfig = NestedNodeConfig(),
    val tags: List<String> = emptyList(),
    val uniqueIds: Set<Int> = emptySet(),
    val stringMap: Map<String, NestedNodeConfig> = emptyMap(),
    val intKeyMap: Map<Int, String> = emptyMap(),
)

@Serializable
private data class RawScalarTarget(
    val paddedCode: String,
    val count: Int,
    val ratio: Double,
    val enabled: Boolean,
    val mode: NodeTestMode,
    val maybeNull: String? = "fallback",
)

class ConfigNodeSerializationTest {
    @Test
    fun `encodeConfigNode and decodeConfigNode round trip rich structures and explicit nulls`() {
        val original = RichNodeConfig(
            byteVal = -12,
            shortVal = 1234,
            intVal = -987654,
            longVal = 9_000_000_000_000L,
            floatVal = 3.25f,
            doubleVal = -42.125,
            boolVal = false,
            charVal = 'P',
            textVal = "world",
            mode = NodeTestMode.ACCURATE,
            nullableWithNonNullDefault = null,
            unsignedVal = 4_000_000_000u,
            unsignedLongVal = 15_000_000_000_000_000_000uL,
            nested = NestedNodeConfig(host = "play.example.com", port = PortNumber(19132)),
            tags = listOf("alpha", "beta"),
            uniqueIds = setOf(10, 20),
            stringMap = mapOf("lobby" to NestedNodeConfig(host = "lobby.local", port = PortNumber(25566))),
            intKeyMap = mapOf(1 to "one", 2 to "two"),
        )

        val encoded = encodeConfigNode(RichNodeConfig.serializer(), original)
        val decoded = decodeConfigNode(RichNodeConfig.serializer(), encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun `decodeConfigNode fills missing fields with defaults and ignores unknown keys`() {
        val doc = configObject {
            this["textVal"] = ConfigString("custom")
            this["obsoleteKey"] = ConfigLong(999L)
            this["nested"] = configObject {
                this["host"] = ConfigString("127.0.0.1")
                this["extraNested"] = ConfigBoolean(true)
            }
        }

        val decoded = decodeConfigNode(RichNodeConfig.serializer(), doc)

        assertEquals("custom", decoded.textVal)
        assertEquals("127.0.0.1", decoded.nested.host)
        assertEquals(PortNumber(25565), decoded.nested.port)
        assertEquals("present", decoded.nullableWithNonNullDefault)
    }

    @Test
    fun `decodeConfigNode preserves raw scalar strings like leading zeros while parsing typed fields`() {
        val doc = configObject {
            this["paddedCode"] = ConfigRawScalar("00123")
            this["count"] = ConfigRawScalar("42")
            this["ratio"] = ConfigRawScalar("1.5")
            this["enabled"] = ConfigRawScalar("TRUE")
            this["mode"] = ConfigRawScalar("ACCURATE")
            this["maybeNull"] = ConfigNull
        }

        val decoded = decodeConfigNode(RawScalarTarget.serializer(), doc)

        assertEquals("00123", decoded.paddedCode)
        assertEquals(42, decoded.count)
        assertEquals(1.5, decoded.ratio)
        assertEquals(true, decoded.enabled)
        assertEquals(NodeTestMode.ACCURATE, decoded.mode)
        assertNull(decoded.maybeNull)
    }

    @Test
    fun `decodeConfigNode accepts ConfigLong for floating point targets and rejects overflow for Int`() {
        val valid = configObject {
            this["paddedCode"] = ConfigString("1")
            this["count"] = ConfigLong(7L)
            this["ratio"] = ConfigLong(5L)
            this["enabled"] = ConfigBoolean(false)
            this["mode"] = ConfigString("FAST")
        }
        assertEquals(5.0, decodeConfigNode(RawScalarTarget.serializer(), valid).ratio)

        val overflow = configObject {
            this["paddedCode"] = ConfigString("1")
            this["count"] = ConfigLong(Int.MAX_VALUE.toLong() + 1L)
            this["ratio"] = ConfigDouble(1.0)
            this["enabled"] = ConfigBoolean(true)
            this["mode"] = ConfigString("FAST")
        }
        assertFailsWith<SerializationException> {
            decodeConfigNode(RawScalarTarget.serializer(), overflow)
        }
    }
}
