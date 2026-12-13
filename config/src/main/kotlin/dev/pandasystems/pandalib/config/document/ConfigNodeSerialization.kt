package dev.pandasystems.pandalib.config.document

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.AbstractDecoder
import kotlinx.serialization.encoding.AbstractEncoder
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.modules.SerializersModule

internal fun <T> decodeConfigNode(
    deserializer: DeserializationStrategy<T>,
    node: ConfigNode,
    serializersModule: SerializersModule = EmptySerializersModule(),
): T = SingleNodeDecoder(node, serializersModule).decodeSerializableValue(deserializer)

internal fun <T> encodeConfigNode(
    serializer: SerializationStrategy<T>,
    value: T,
    serializersModule: SerializersModule = EmptySerializersModule(),
): ConfigNode {
    var result: ConfigNode? = null
    ConfigNodeEncoder(serializersModule) { encoded ->
        result = encoded
    }.encodeSerializableValue(serializer, value)
    return result ?: throw SerializationException("Serializer ${serializer.descriptor.serialName} produced no output")
}

private val uByteDescriptor = UByte.serializer().descriptor
private val uShortDescriptor = UShort.serializer().descriptor
private val uIntDescriptor = UInt.serializer().descriptor
private val uLongDescriptor = ULong.serializer().descriptor

@OptIn(ExperimentalSerializationApi::class)
private class SingleNodeDecoder(
    private val node: ConfigNode,
    override val serializersModule: SerializersModule,
) : AbstractDecoder() {
    override fun decodeElementIndex(descriptor: SerialDescriptor): Int =
        throw SerializationException("Unexpected decodeElementIndex call on non-composite node $node")

    override fun decodeNotNullMark(): Boolean = node !is ConfigNull

    override fun decodeNull(): Nothing? {
        if (node !is ConfigNull) {
            throw SerializationException("Expected null, found $node")
        }
        return null
    }

    override fun decodeBoolean(): Boolean = when (node) {
        is ConfigBoolean -> node.value
        is ConfigRawScalar -> node.asBooleanOrNull()
            ?: throw SerializationException("Invalid boolean value '${node.content}'")
        else -> throw SerializationException("Expected boolean, found $node")
    }

    override fun decodeByte(): Byte {
        val longValue = decodeIntegralRange("byte", Byte.MIN_VALUE.toLong(), Byte.MAX_VALUE.toLong())
        return longValue.toByte()
    }

    override fun decodeShort(): Short {
        val longValue = decodeIntegralRange("short", Short.MIN_VALUE.toLong(), Short.MAX_VALUE.toLong())
        return longValue.toShort()
    }

    override fun decodeInt(): Int {
        val longValue = decodeIntegralRange("int", Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
        return longValue.toInt()
    }

    override fun decodeLong(): Long = when (node) {
        is ConfigLong -> node.value
        is ConfigRawScalar -> node.content.toLongOrNull()
            ?: throw SerializationException("Invalid long value '${node.content}'")
        else -> throw SerializationException("Expected integer/long, found $node")
    }

    override fun decodeFloat(): Float = decodeDouble().toFloat()

    override fun decodeDouble(): Double = when (node) {
        is ConfigDouble -> node.value
        is ConfigLong -> node.value.toDouble()
        is ConfigRawScalar -> node.content.toDoubleOrNull()
            ?: throw SerializationException("Invalid floating-point value '${node.content}'")
        else -> throw SerializationException("Expected number, found $node")
    }

    override fun decodeChar(): Char {
        val text = decodeString()
        if (text.length != 1) {
            throw SerializationException("Expected single character string, found '$text'")
        }
        return text[0]
    }

    override fun decodeString(): String = when (node) {
        is ConfigString -> node.value
        is ConfigRawScalar -> node.content
        else -> throw SerializationException("Expected string, found $node")
    }

    override fun decodeEnum(enumDescriptor: SerialDescriptor): Int {
        val name = decodeString()
        val index = enumDescriptor.getElementIndex(name)
        if (index == CompositeDecoder.UNKNOWN_NAME) {
            throw SerializationException("Unknown enum entry '$name' for ${enumDescriptor.serialName}")
        }
        return index
    }

    override fun decodeInline(descriptor: SerialDescriptor): Decoder = when (descriptor) {
        uByteDescriptor -> UnsignedNodeDecoder(node, serializersModule)
        uShortDescriptor -> UnsignedNodeDecoder(node, serializersModule)
        uIntDescriptor -> UnsignedNodeDecoder(node, serializersModule)
        uLongDescriptor -> UnsignedNodeDecoder(node, serializersModule)
        else -> this
    }

    override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder = when (descriptor.kind) {
        StructureKind.CLASS, StructureKind.OBJECT, is PolymorphicKind -> {
            val obj = node as? ConfigObject
                ?: throw SerializationException("Expected object for ${descriptor.serialName}, found $node")
            ObjectNodeDecoder(descriptor, obj, serializersModule)
        }

        StructureKind.LIST -> {
            val array = node as? ConfigArray
                ?: throw SerializationException("Expected array for ${descriptor.serialName}, found $node")
            ArrayNodeDecoder(array, serializersModule)
        }

        StructureKind.MAP -> {
            val obj = node as? ConfigObject
                ?: throw SerializationException("Expected map/object for ${descriptor.serialName}, found $node")
            MapNodeDecoder(obj, serializersModule)
        }

        else -> throw SerializationException("Unsupported structure kind ${descriptor.kind} for ${descriptor.serialName}")
    }

    private fun decodeIntegralRange(typeName: String, min: Long, max: Long): Long {
        val value = decodeLong()
        if (value !in min..max) {
            throw SerializationException("Value $value is out of range for $typeName")
        }
        return value
    }
}

@OptIn(ExperimentalSerializationApi::class)
private class UnsignedNodeDecoder(
    private val node: ConfigNode,
    override val serializersModule: SerializersModule,
) : AbstractDecoder() {
    override fun decodeElementIndex(descriptor: SerialDescriptor): Int =
        throw SerializationException("Unexpected decodeElementIndex call on unsigned inline node $node")

    override fun decodeByte(): Byte {
        val uLong = decodeULongValue("UByte", UByte.MAX_VALUE.toULong())
        return uLong.toUByte().toByte()
    }

    override fun decodeShort(): Short {
        val uLong = decodeULongValue("UShort", UShort.MAX_VALUE.toULong())
        return uLong.toUShort().toShort()
    }

    override fun decodeInt(): Int {
        val uLong = decodeULongValue("UInt", UInt.MAX_VALUE.toULong())
        return uLong.toUInt().toInt()
    }

    override fun decodeLong(): Long = decodeULongValue("ULong", ULong.MAX_VALUE).toLong()

    private fun decodeULongValue(typeName: String, max: ULong): ULong {
        val parsed = when (node) {
            is ConfigLong -> {
                if (node.value < 0L) {
                    throw SerializationException("Negative value ${node.value} is invalid for $typeName")
                }
                node.value.toULong()
            }

            is ConfigRawScalar -> node.content.toULongOrNull()
                ?: throw SerializationException("Invalid unsigned value '${node.content}' for $typeName")

            else -> throw SerializationException("Expected unsigned integer for $typeName, found $node")
        }

        if (parsed > max) {
            throw SerializationException("Value $parsed is out of range for $typeName")
        }
        return parsed
    }
}

@OptIn(ExperimentalSerializationApi::class)
private abstract class DelegatingCompositeNodeDecoder(
    override val serializersModule: SerializersModule,
) : AbstractDecoder() {
    protected abstract val currentNode: ConfigNode

    private fun elementDecoder(): SingleNodeDecoder = SingleNodeDecoder(currentNode, serializersModule)

    override fun decodeNotNullMark(): Boolean = elementDecoder().decodeNotNullMark()

    override fun decodeNull(): Nothing? = elementDecoder().decodeNull()

    override fun decodeBoolean(): Boolean = elementDecoder().decodeBoolean()

    override fun decodeByte(): Byte = elementDecoder().decodeByte()

    override fun decodeShort(): Short = elementDecoder().decodeShort()

    override fun decodeInt(): Int = elementDecoder().decodeInt()

    override fun decodeLong(): Long = elementDecoder().decodeLong()

    override fun decodeFloat(): Float = elementDecoder().decodeFloat()

    override fun decodeDouble(): Double = elementDecoder().decodeDouble()

    override fun decodeChar(): Char = elementDecoder().decodeChar()

    override fun decodeString(): String = elementDecoder().decodeString()

    override fun decodeEnum(enumDescriptor: SerialDescriptor): Int =
        elementDecoder().decodeEnum(enumDescriptor)

    override fun decodeInline(descriptor: SerialDescriptor): Decoder =
        elementDecoder().decodeInline(descriptor)

    override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder =
        elementDecoder().beginStructure(descriptor)

    override fun <T> decodeSerializableValue(
        deserializer: DeserializationStrategy<T>,
        previousValue: T?,
    ): T = elementDecoder().decodeSerializableValue(deserializer, previousValue)
}

@OptIn(ExperimentalSerializationApi::class)
private class ObjectNodeDecoder(
    descriptor: SerialDescriptor,
    obj: ConfigObject,
    serializersModule: SerializersModule,
) : DelegatingCompositeNodeDecoder(serializersModule) {
    private val entries: List<Pair<Int, ConfigNode>> = obj.entries.mapNotNull { (key, value) ->
        val index = descriptor.getElementIndex(key)
        if (index == CompositeDecoder.UNKNOWN_NAME) null else index to value
    }

    private var cursor = 0
    override var currentNode: ConfigNode = ConfigNull
        private set

    override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        if (cursor >= entries.size) return CompositeDecoder.DECODE_DONE
        val (index, value) = entries[cursor++]
        currentNode = value
        return index
    }
}

@OptIn(ExperimentalSerializationApi::class)
private class ArrayNodeDecoder(
    private val array: ConfigArray,
    serializersModule: SerializersModule,
) : DelegatingCompositeNodeDecoder(serializersModule) {
    private var cursor = 0
    override var currentNode: ConfigNode = ConfigNull
        private set

    override fun decodeCollectionSize(descriptor: SerialDescriptor): Int = array.elements.size

    override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        if (cursor >= array.elements.size) return CompositeDecoder.DECODE_DONE
        currentNode = array.elements[cursor]
        return cursor++
    }
}

@OptIn(ExperimentalSerializationApi::class)
private class MapNodeDecoder(
    obj: ConfigObject,
    serializersModule: SerializersModule,
) : DelegatingCompositeNodeDecoder(serializersModule) {
    private val flatEntries: List<ConfigNode> = obj.entries.flatMap { (key, value) ->
        listOf(ConfigRawScalar(key), value)
    }

    private var cursor = 0
    override var currentNode: ConfigNode = ConfigNull
        private set

    override fun decodeCollectionSize(descriptor: SerialDescriptor): Int = flatEntries.size / 2

    override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        if (cursor >= flatEntries.size) return CompositeDecoder.DECODE_DONE
        currentNode = flatEntries[cursor]
        return cursor++
    }
}

@OptIn(ExperimentalSerializationApi::class)
private abstract class BaseNodeEncoder(
    override val serializersModule: SerializersModule,
) : AbstractEncoder() {
    protected abstract fun consumeNode(node: ConfigNode)

    override fun encodeNull() = consumeNode(ConfigNull)

    override fun encodeBoolean(value: Boolean) = consumeNode(ConfigBoolean(value))

    override fun encodeByte(value: Byte) = consumeNode(ConfigLong(value.toLong()))

    override fun encodeShort(value: Short) = consumeNode(ConfigLong(value.toLong()))

    override fun encodeInt(value: Int) = consumeNode(ConfigLong(value.toLong()))

    override fun encodeLong(value: Long) = consumeNode(ConfigLong(value))

    override fun encodeFloat(value: Float) = consumeNode(ConfigDouble(value.toDouble()))

    override fun encodeDouble(value: Double) = consumeNode(ConfigDouble(value))

    override fun encodeChar(value: Char) = consumeNode(ConfigString(value.toString()))

    override fun encodeString(value: String) = consumeNode(ConfigString(value))

    override fun encodeEnum(enumDescriptor: SerialDescriptor, index: Int) {
        consumeNode(ConfigString(enumDescriptor.getElementName(index)))
    }

    override fun encodeInline(descriptor: SerialDescriptor): Encoder = when (descriptor) {
        uByteDescriptor, uShortDescriptor, uIntDescriptor, uLongDescriptor ->
            UnsignedNodeEncoder(descriptor, serializersModule, ::consumeNode)
        else -> ConfigNodeEncoder(serializersModule, ::consumeNode)
    }

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder = when (descriptor.kind) {
        StructureKind.CLASS, StructureKind.OBJECT, is PolymorphicKind ->
            ObjectNodeEncoder(serializersModule, ::consumeNode)

        StructureKind.LIST ->
            ArrayNodeEncoder(serializersModule, ::consumeNode)

        StructureKind.MAP ->
            MapNodeEncoder(serializersModule, ::consumeNode)

        else -> throw SerializationException("Unsupported structure kind ${descriptor.kind} for ${descriptor.serialName}")
    }
}

private class ConfigNodeEncoder(
    serializersModule: SerializersModule,
    private val onNode: (ConfigNode) -> Unit,
) : BaseNodeEncoder(serializersModule) {
    override fun consumeNode(node: ConfigNode) = onNode(node)
}

@OptIn(ExperimentalSerializationApi::class)
private class UnsignedNodeEncoder(
    private val inlineDescriptor: SerialDescriptor,
    override val serializersModule: SerializersModule,
    private val onNode: (ConfigNode) -> Unit,
) : AbstractEncoder() {
    override fun encodeByte(value: Byte) {
        onNode(ConfigLong(value.toUByte().toLong()))
    }

    override fun encodeShort(value: Short) {
        onNode(ConfigLong(value.toUShort().toLong()))
    }

    override fun encodeInt(value: Int) {
        onNode(ConfigLong(value.toUInt().toLong()))
    }

    override fun encodeLong(value: Long) {
        val node = if (value >= 0L) {
            ConfigLong(value)
        } else {
            ConfigRawScalar(value.toULong().toString())
        }
        onNode(node)
    }

    override fun encodeValue(value: Any) {
        throw SerializationException("Unexpected encodeValue($value) for ${inlineDescriptor.serialName}")
    }
}

@OptIn(ExperimentalSerializationApi::class)
private class ObjectNodeEncoder(
    serializersModule: SerializersModule,
    private val onComplete: (ConfigObject) -> Unit,
) : BaseNodeEncoder(serializersModule) {
    private val entries = linkedMapOf<String, ConfigNode>()
    private var pendingKey: String? = null

    override fun shouldEncodeElementDefault(descriptor: SerialDescriptor, index: Int): Boolean = true

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        pendingKey = descriptor.getElementName(index)
        return true
    }

    override fun consumeNode(node: ConfigNode) {
        val key = checkNotNull(pendingKey) { "Encoded element value without a pending property key" }
        pendingKey = null
        entries[key] = node
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        onComplete(ConfigObject(entries))
    }
}

private class ArrayNodeEncoder(
    serializersModule: SerializersModule,
    private val onComplete: (ConfigArray) -> Unit,
) : BaseNodeEncoder(serializersModule) {
    private val elements = mutableListOf<ConfigNode>()

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean = true

    override fun consumeNode(node: ConfigNode) {
        elements.add(node)
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        onComplete(ConfigArray(elements))
    }
}

private class MapNodeEncoder(
    serializersModule: SerializersModule,
    private val onComplete: (ConfigObject) -> Unit,
) : BaseNodeEncoder(serializersModule) {
    private val entries = linkedMapOf<String, ConfigNode>()
    private var expectingKey = false
    private var pendingKey: String? = null

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        expectingKey = (index % 2 == 0)
        return true
    }

    override fun consumeNode(node: ConfigNode) {
        if (expectingKey) {
            val primitive = node as? ConfigPrimitive
                ?: throw SerializationException("Map keys must be primitive values, found $node")
            pendingKey = primitive.content
        } else {
            val key = checkNotNull(pendingKey) { "Encoded map value without a preceding key" }
            pendingKey = null
            entries[key] = node
        }
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        onComplete(ConfigObject(entries))
    }
}
