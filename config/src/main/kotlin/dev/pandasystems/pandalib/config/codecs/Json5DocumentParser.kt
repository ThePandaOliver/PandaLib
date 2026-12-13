package dev.pandasystems.pandalib.config.codecs

import dev.pandasystems.pandalib.config.document.ConfigArray
import dev.pandasystems.pandalib.config.document.ConfigBoolean
import dev.pandasystems.pandalib.config.document.ConfigDouble
import dev.pandasystems.pandalib.config.document.ConfigLong
import dev.pandasystems.pandalib.config.document.ConfigNode
import dev.pandasystems.pandalib.config.document.ConfigNull
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigString
import kotlinx.serialization.SerializationException
import java.math.BigInteger

internal object Json5DocumentParser {
    fun parse(input: String): ConfigNode = ParserState(input).parseDocument()

    fun parseObject(input: String): ConfigObject =
        parse(input) as? ConfigObject
            ?: throw SerializationException("Expected root json5 document to be an object")

    private class ParserState(private val input: String) {
        private var pos = 0

        fun parseDocument(): ConfigNode {
            skipWhitespaceAndComments()
            if (isEof()) {
                throw error("Empty JSON5 document")
            }
            val value = parseValue()
            skipWhitespaceAndComments()
            if (!isEof()) {
                throw error("Unexpected trailing character '${peek()}'")
            }
            return value
        }

        private fun parseValue(): ConfigNode {
            skipWhitespaceAndComments()
            if (isEof()) {
                throw error("Unexpected end of input while expecting a value")
            }
            return when (val ch = peek()) {
                '{' -> parseObjectNode()
                '[' -> parseArrayNode()
                '"', '\'' -> ConfigString(parseQuotedString())
                '+', '-', '.', in '0'..'9' -> parseNumber()
                'I', 'N' -> parseSpecialNumber(negative = false)
                't' -> {
                    expectKeyword("true")
                    ConfigBoolean(true)
                }
                'f' -> {
                    expectKeyword("false")
                    ConfigBoolean(false)
                }
                'n' -> {
                    expectKeyword("null")
                    ConfigNull
                }
                else -> throw error("Unexpected character '$ch' while parsing JSON5 value")
            }
        }

        private fun parseObjectNode(): ConfigObject {
            expectChar('{')
            val entries = linkedMapOf<String, ConfigNode>()
            skipWhitespaceAndComments()
            if (tryConsume('}')) {
                return ConfigObject(entries)
            }

            while (true) {
                skipWhitespaceAndComments()
                if (tryConsume('}')) {
                    return ConfigObject(entries)
                }
                val key = parseObjectKey()
                skipWhitespaceAndComments()
                expectChar(':')
                val value = parseValue()
                entries[key] = value
                skipWhitespaceAndComments()
                if (tryConsume(',')) {
                    continue
                }
                if (tryConsume('}')) {
                    return ConfigObject(entries)
                }
                throw error("Expected ',' or '}' in object")
            }
        }

        private fun parseArrayNode(): ConfigArray {
            expectChar('[')
            val elements = mutableListOf<ConfigNode>()
            skipWhitespaceAndComments()
            if (tryConsume(']')) {
                return ConfigArray(elements)
            }

            while (true) {
                skipWhitespaceAndComments()
                if (tryConsume(']')) {
                    return ConfigArray(elements)
                }
                elements.add(parseValue())
                skipWhitespaceAndComments()
                if (tryConsume(',')) {
                    continue
                }
                if (tryConsume(']')) {
                    return ConfigArray(elements)
                }
                throw error("Expected ',' or ']' in array")
            }
        }

        private fun parseObjectKey(): String {
            if (isEof()) {
                throw error("Unexpected end of input while expecting object key")
            }
            return when (peek()) {
                '"', '\'' -> parseQuotedString()
                else -> parseIdentifierName()
            }
        }

        private fun parseIdentifierName(): String {
            val builder = StringBuilder()
            val first = readIdentifierChar(isStart = true)
            builder.append(first)
            while (!isEof()) {
                val checkpoint = pos
                val next = tryReadIdentifierPart()
                if (next == null) {
                    pos = checkpoint
                    break
                }
                builder.append(next)
            }
            return builder.toString()
        }

        private fun readIdentifierChar(isStart: Boolean): Char {
            val ch = nextIdentifierCharOrNull()
                ?: throw error("Expected identifier character")
            val valid = if (isStart) isIdentifierStart(ch) else isIdentifierPart(ch)
            if (!valid) {
                throw error("Invalid identifier character '$ch'")
            }
            return ch
        }

        private fun tryReadIdentifierPart(): Char? {
            val ch = nextIdentifierCharOrNull() ?: return null
            return ch.takeIf(::isIdentifierPart)
        }

        private fun nextIdentifierCharOrNull(): Char? {
            if (isEof()) return null
            val ch = peek()
            if (ch == '\\') {
                pos++
                if (isEof() || consume() != 'u') {
                    throw error("Invalid escape in identifier name; expected \\uXXXX")
                }
                return readHexCodeUnit(4).toChar()
            }
            pos++
            return ch
        }

        private fun parseQuotedString(): String {
            val quote = consume()
            val builder = StringBuilder()
            while (true) {
                if (isEof()) {
                    throw error("Unterminated string literal")
                }
                when (val ch = consume()) {
                    quote -> return builder.toString()
                    '\n', '\r' -> throw error("Unescaped line terminator inside string literal")
                    '\\' -> appendEscapeSequence(builder)
                    else -> builder.append(ch)
                }
            }
        }

        private fun appendEscapeSequence(builder: StringBuilder) {
            if (isEof()) {
                throw error("Unterminated escape sequence")
            }
            when (val escaped = consume()) {
                '\'' -> builder.append('\'')
                '"' -> builder.append('"')
                '\\' -> builder.append('\\')
                'b' -> builder.append('\b')
                'f' -> builder.append('\u000C')
                'n' -> builder.append('\n')
                'r' -> builder.append('\r')
                't' -> builder.append('\t')
                'v' -> builder.append('\u000B')
                '0' -> {
                    if (!isEof() && peek() in '0'..'9') {
                        throw error("Octal-style \\0 followed by digit is not allowed in JSON5")
                    }
                    builder.append('\u0000')
                }
                in '1'..'9' -> throw error("Numeric escape '\\$escaped' is not allowed in JSON5")
                'x' -> builder.append(readHexCodeUnit(2).toChar())
                'u' -> builder.append(readHexCodeUnit(4).toChar())
                '\n', '\u2028', '\u2029' -> Unit
                '\r' -> {
                    if (!isEof() && peek() == '\n') {
                        pos++
                    }
                }
                else -> builder.append(escaped)
            }
        }

        private fun readHexCodeUnit(digits: Int): Int {
            var value = 0
            repeat(digits) {
                if (isEof()) {
                    throw error("Incomplete hex escape sequence")
                }
                val ch = consume()
                val hex = Character.digit(ch, 16)
                if (hex < 0) {
                    throw error("Invalid hex digit '$ch' in escape sequence")
                }
                value = (value shl 4) or hex
            }
            return value
        }

        private fun parseNumber(): ConfigNode {
            val start = pos
            var negative = false
            if (peek() == '-') {
                negative = true
                pos++
            } else if (peek() == '+') {
                pos++
            }

            if (isEof()) {
                throw error("Unexpected end of input after sign")
            }

            val next = peek()
            if (next == 'I' || next == 'N') {
                return parseSpecialNumber(negative)
            }

            if (next == '0' && pos + 1 < input.length && (input[pos + 1] == 'x' || input[pos + 1] == 'X')) {
                pos += 2
                val hexStart = pos
                while (!isEof() && isHexDigit(peek())) {
                    pos++
                }
                if (pos == hexStart) {
                    throw error("Expected hexadecimal digits after 0x")
                }
                ensureLiteralBoundary()
                val digits = input.substring(hexStart, pos)
                val magnitude = BigInteger(digits, 16)
                val signed = if (negative) magnitude.negate() else magnitude
                return if (signed >= BigInteger.valueOf(Long.MIN_VALUE) &&
                    signed <= BigInteger.valueOf(Long.MAX_VALUE)
                ) {
                    ConfigLong(signed.toLong())
                } else {
                    ConfigDouble(signed.toDouble())
                }
            }

            var hasDecimalOrExponent = false
            if (peek() == '.') {
                hasDecimalOrExponent = true
                pos++
                val fracStart = pos
                while (!isEof() && peek() in '0'..'9') {
                    pos++
                }
                if (pos == fracStart) {
                    throw error("Expected digits after leading decimal point")
                }
            } else if (peek() == '0') {
                pos++
                if (!isEof() && peek() in '0'..'9') {
                    throw error("Leading zeros are not permitted in JSON5 numbers")
                }
                if (tryConsume('.')) {
                    hasDecimalOrExponent = true
                    while (!isEof() && peek() in '0'..'9') {
                        pos++
                    }
                }
            } else if (peek() in '1'..'9') {
                while (!isEof() && peek() in '0'..'9') {
                    pos++
                }
                if (tryConsume('.')) {
                    hasDecimalOrExponent = true
                    while (!isEof() && peek() in '0'..'9') {
                        pos++
                    }
                }
            } else {
                throw error("Unexpected character '${peek()}' in number")
            }

            if (!isEof() && (peek() == 'e' || peek() == 'E')) {
                hasDecimalOrExponent = true
                pos++
                if (!isEof() && (peek() == '+' || peek() == '-')) {
                    pos++
                }
                val expStart = pos
                while (!isEof() && peek() in '0'..'9') {
                    pos++
                }
                if (pos == expStart) {
                    throw error("Expected digits in number exponent")
                }
            }

            ensureLiteralBoundary()
            val raw = input.substring(start, pos)
            if (!hasDecimalOrExponent) {
                raw.toLongOrNull()?.let { return ConfigLong(it) }
            }
            val parsedDouble = raw.toDoubleOrNull()
                ?: throw error("Invalid numeric literal '$raw'")
            return ConfigDouble(parsedDouble)
        }

        private fun parseSpecialNumber(negative: Boolean): ConfigNode = when (peek()) {
            'I' -> {
                expectKeyword("Infinity")
                ConfigDouble(if (negative) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY)
            }
            'N' -> {
                expectKeyword("NaN")
                ConfigDouble(Double.NaN)
            }
            else -> throw error("Unexpected character '${peek()}' while parsing number")
        }

        private fun expectKeyword(keyword: String) {
            if (!input.startsWith(keyword, startIndex = pos)) {
                throw error("Expected '$keyword'")
            }
            pos += keyword.length
            ensureLiteralBoundary()
        }

        private fun ensureLiteralBoundary() {
            if (!isEof() && isIdentifierPart(peek())) {
                throw error("Unexpected identifier character '${peek()}' after literal")
            }
        }

        private fun skipWhitespaceAndComments() {
            while (!isEof()) {
                val ch = peek()
                if (isJson5Whitespace(ch)) {
                    pos++
                    continue
                }
                if (ch == '/' && pos + 1 < input.length) {
                    when (input[pos + 1]) {
                        '/' -> {
                            pos += 2
                            while (!isEof() && !isLineTerminator(peek())) {
                                pos++
                            }
                            continue
                        }
                        '*' -> {
                            pos += 2
                            val endIndex = input.indexOf("*/", startIndex = pos)
                            if (endIndex < 0) {
                                throw error("Unterminated block comment")
                            }
                            pos = endIndex + 2
                            continue
                        }
                    }
                }
                break
            }
        }

        private fun isEof(): Boolean = pos >= input.length

        private fun peek(): Char = input[pos]

        private fun consume(): Char = input[pos++]

        private fun tryConsume(expected: Char): Boolean {
            if (!isEof() && peek() == expected) {
                pos++
                return true
            }
            return false
        }

        private fun expectChar(expected: Char) {
            if (isEof() || peek() != expected) {
                val found = if (isEof()) "EOF" else "'${peek()}'"
                throw error("Expected '$expected', found $found")
            }
            pos++
        }

        private fun error(message: String): SerializationException =
            SerializationException("JSON5 parse error at index $pos: $message")
    }

    private fun isHexDigit(ch: Char): Boolean =
        ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'

    private fun isLineTerminator(ch: Char): Boolean =
        ch == '\n' || ch == '\r' || ch == '\u2028' || ch == '\u2029'

    private fun isJson5Whitespace(ch: Char): Boolean = when (ch) {
        '\t', '\n', '\u000B', '\u000C', '\r', ' ', '\u00A0', '\u2028', '\u2029', '\uFEFF' -> true
        else -> ch.category == CharCategory.SPACE_SEPARATOR
    }

    private fun isIdentifierStart(ch: Char): Boolean =
        ch == '$' || ch == '_' || ch.isLetter() || ch.category == CharCategory.LETTER_NUMBER

    private fun isIdentifierPart(ch: Char): Boolean =
        isIdentifierStart(ch) ||
            ch == '\u200C' ||
            ch == '\u200D' ||
            ch.category == CharCategory.NON_SPACING_MARK ||
            ch.category == CharCategory.COMBINING_SPACING_MARK ||
            ch.category == CharCategory.DECIMAL_DIGIT_NUMBER ||
            ch.category == CharCategory.CONNECTOR_PUNCTUATION
}
