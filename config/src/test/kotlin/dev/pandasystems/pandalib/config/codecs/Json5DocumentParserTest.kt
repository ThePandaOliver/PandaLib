package dev.pandasystems.pandalib.config.codecs

import dev.pandasystems.pandalib.config.document.ConfigArray
import dev.pandasystems.pandalib.config.document.ConfigBoolean
import dev.pandasystems.pandalib.config.document.ConfigDouble
import dev.pandasystems.pandalib.config.document.ConfigLong
import dev.pandasystems.pandalib.config.document.ConfigNull
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigString
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class Json5DocumentParserTest {
    @Test
    fun `parses JSON5 objects, comments, unquoted keys, escapes, numbers, and trailing commas`() {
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
              items: [
                1,
                -2,
                { nested: 'ok', },
              ],
            }
        """.trimIndent()

        val root = Json5DocumentParser.parseObject(text)

        assertEquals(ConfigString("single-quoted"), root["unquotedKey"])
        assertEquals(ConfigString("line1\nline2\tAB\u000B\u0000"), root["\$dollar_key"])
        assertEquals(ConfigString("hello world"), root["continued"])
        assertEquals(ConfigBoolean(true), root["abc"])
        assertEquals(ConfigBoolean(false), root["flagFalse"])
        assertEquals(ConfigNull, root["nothing"])
        assertEquals(ConfigLong(42L), root["hexPositive"])
        assertEquals(ConfigLong(-16L), root["hexNegative"])
        assertEquals(ConfigDouble(0.5), root["leadingDot"])
        assertEquals(ConfigDouble(5.0), root["trailingDot"])
        assertEquals(ConfigDouble(150.0), root["signedExp"])
        assertEquals(ConfigDouble(Double.POSITIVE_INFINITY), root["posInf"])
        assertEquals(ConfigDouble(Double.NEGATIVE_INFINITY), root["negInf"])
        val nanValue = (root["notANumber"] as ConfigDouble).value
        assertTrue(nanValue.isNaN())

        val items = root["items"] as ConfigArray
        assertEquals(3, items.elements.size)
        assertEquals(ConfigLong(1L), items.elements[0])
        assertEquals(ConfigLong(-2L), items.elements[1])
        assertEquals(ConfigString("ok"), (items.elements[2] as ConfigObject)["nested"])
    }

    @Test
    fun `rejects invalid JSON5 syntax`() {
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
                Json5DocumentParser.parseObject(input)
            }
        }
    }
}
