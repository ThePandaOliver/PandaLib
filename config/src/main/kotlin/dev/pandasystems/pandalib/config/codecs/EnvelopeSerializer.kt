package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.*
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.modules.SerializersModule

internal sealed interface HeaderField {
    val name: String
    val comment: String?
    val descriptor: SerialDescriptor
    val nullableDeserializer: DeserializationStrategy<Any?>

    data class StringField(
        override val name: String,
        val value: String,
        override val comment: String? = null,
    ) : HeaderField {
        override val descriptor: SerialDescriptor = String.serializer().descriptor
        override val nullableDeserializer: DeserializationStrategy<Any?> = String.serializer().nullable
    }

    data class IntField(
        override val name: String,
        val value: Int,
        override val comment: String? = null,
    ) : HeaderField {
        override val descriptor: SerialDescriptor = Int.serializer().descriptor
        override val nullableDeserializer: DeserializationStrategy<Any?> = Int.serializer().nullable
    }
}

internal fun <T> prependHeaderField(
    serializer: SerializationStrategy<T>,
    field: HeaderField,
): SerializationStrategy<T> {
    if (serializer.descriptor.kind != StructureKind.CLASS) {
        return serializer
    }
    if (serializer is EnvelopeSerializationStrategy<T>) {
        if (serializer.headers.any { it.name == field.name } ||
            serializer.delegate.descriptor.getElementIndex(field.name) != CompositeDecoder.UNKNOWN_NAME
        ) {
            return serializer
        }
        return EnvelopeSerializationStrategy(serializer.delegate, listOf(field) + serializer.headers)
    }
    if (serializer.descriptor.getElementIndex(field.name) != CompositeDecoder.UNKNOWN_NAME) {
        return serializer
    }
    return EnvelopeSerializationStrategy(serializer, listOf(field))
}

internal open class EnvelopeSerializationStrategy<T>(
    val delegate: SerializationStrategy<T>,
    val headers: List<HeaderField>,
) : SerializationStrategy<T> {
    init {
        require(delegate.descriptor.kind == StructureKind.CLASS) {
            "Envelope configs must serialize as a class structure, found ${delegate.descriptor.kind}"
        }
        val seen = hashSetOf<String>()
        for (header in headers) {
            require(header.name.isNotBlank()) { "Header field name must not be blank" }
            require(seen.add(header.name)) { "Duplicate header field '${header.name}'" }
            require(delegate.descriptor.getElementIndex(header.name) == CompositeDecoder.UNKNOWN_NAME) {
                "Config class ${delegate.descriptor.serialName} already declares property '${header.name}'"
            }
        }
    }

    override val descriptor: SerialDescriptor = EnvelopeDescriptor(
        delegate = delegate.descriptor,
        headers = headers,
    )

    override fun serialize(encoder: Encoder, value: T) {
        delegate.serialize(HeaderInjectingEncoder(encoder), value)
    }

    private inner class HeaderInjectingEncoder(
        private val delegateEncoder: Encoder,
    ) : Encoder by delegateEncoder {
        private var intercepted = false

        override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
            if (intercepted) {
                return delegateEncoder.beginStructure(descriptor)
            }
            intercepted = true
            val rootDesc = this@EnvelopeSerializationStrategy.descriptor
            val composite = delegateEncoder.beginStructure(rootDesc)
            headers.forEachIndexed { index, header ->
                when (header) {
                    is HeaderField.StringField -> composite.encodeStringElement(rootDesc, index, header.value)
                    is HeaderField.IntField -> composite.encodeIntElement(rootDesc, index, header.value)
                }
            }
            return HeaderShiftingCompositeEncoder(composite)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inner class HeaderShiftingCompositeEncoder(
        private val delegateComposite: CompositeEncoder,
    ) : CompositeEncoder {
        private val rootDescriptor: SerialDescriptor
            get() = this@EnvelopeSerializationStrategy.descriptor
        private val offset: Int
            get() = headers.size

        override val serializersModule: SerializersModule
            get() = delegateComposite.serializersModule

        override fun endStructure(descriptor: SerialDescriptor) =
            delegateComposite.endStructure(rootDescriptor)

        override fun shouldEncodeElementDefault(descriptor: SerialDescriptor, index: Int): Boolean =
            delegateComposite.shouldEncodeElementDefault(rootDescriptor, index + offset)

        override fun encodeBooleanElement(descriptor: SerialDescriptor, index: Int, value: Boolean) =
            delegateComposite.encodeBooleanElement(rootDescriptor, index + offset, value)

        override fun encodeByteElement(descriptor: SerialDescriptor, index: Int, value: Byte) =
            delegateComposite.encodeByteElement(rootDescriptor, index + offset, value)

        override fun encodeShortElement(descriptor: SerialDescriptor, index: Int, value: Short) =
            delegateComposite.encodeShortElement(rootDescriptor, index + offset, value)

        override fun encodeCharElement(descriptor: SerialDescriptor, index: Int, value: Char) =
            delegateComposite.encodeCharElement(rootDescriptor, index + offset, value)

        override fun encodeIntElement(descriptor: SerialDescriptor, index: Int, value: Int) =
            delegateComposite.encodeIntElement(rootDescriptor, index + offset, value)

        override fun encodeLongElement(descriptor: SerialDescriptor, index: Int, value: Long) =
            delegateComposite.encodeLongElement(rootDescriptor, index + offset, value)

        override fun encodeFloatElement(descriptor: SerialDescriptor, index: Int, value: Float) =
            delegateComposite.encodeFloatElement(rootDescriptor, index + offset, value)

        override fun encodeDoubleElement(descriptor: SerialDescriptor, index: Int, value: Double) =
            delegateComposite.encodeDoubleElement(rootDescriptor, index + offset, value)

        override fun encodeStringElement(descriptor: SerialDescriptor, index: Int, value: String) =
            delegateComposite.encodeStringElement(rootDescriptor, index + offset, value)

        override fun encodeInlineElement(descriptor: SerialDescriptor, index: Int): Encoder =
            delegateComposite.encodeInlineElement(rootDescriptor, index + offset)

        override fun <E> encodeSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            serializer: SerializationStrategy<E>,
            value: E,
        ) = delegateComposite.encodeSerializableElement(rootDescriptor, index + offset, serializer, value)

        override fun <E : Any> encodeNullableSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            serializer: SerializationStrategy<E>,
            value: E?,
        ) = delegateComposite.encodeNullableSerializableElement(rootDescriptor, index + offset, serializer, value)
    }

    @OptIn(SealedSerializationApi::class)
    private class EnvelopeDescriptor(
        private val delegate: SerialDescriptor,
        private val headers: List<HeaderField>,
    ) : SerialDescriptor {
        private val headerAnnotations: List<List<Annotation>> = headers.map { header ->
            val text = header.comment?.takeIf { it.isNotBlank() }
            if (text != null) listOf(ConfigComment(*text.lines().toTypedArray())) else emptyList()
        }

        override val serialName: String
            get() = delegate.serialName

        override val kind: SerialKind
            get() = delegate.kind

        override val isNullable: Boolean
            get() = delegate.isNullable

        override val isInline: Boolean
            get() = delegate.isInline

        override val annotations: List<Annotation>
            get() = delegate.annotations

        override val elementsCount: Int
            get() = delegate.elementsCount + headers.size

        override fun getElementName(index: Int): String =
            if (index < headers.size) headers[index].name else delegate.getElementName(index - headers.size)

        override fun getElementIndex(name: String): Int {
            val headerIndex = headers.indexOfFirst { it.name == name }
            if (headerIndex >= 0) return headerIndex
            val delegateIndex = delegate.getElementIndex(name)
            return if (delegateIndex == CompositeDecoder.UNKNOWN_NAME) delegateIndex else delegateIndex + headers.size
        }

        override fun getElementAnnotations(index: Int): List<Annotation> =
            if (index < headers.size) headerAnnotations[index] else delegate.getElementAnnotations(index - headers.size)

        override fun getElementDescriptor(index: Int): SerialDescriptor =
            if (index < headers.size) headers[index].descriptor else delegate.getElementDescriptor(index - headers.size)

        override fun isElementOptional(index: Int): Boolean =
            if (index < headers.size) true else delegate.isElementOptional(index - headers.size)
    }
}

internal class EnvelopeSerializer<T>(
    private val kDelegate: KSerializer<T>,
    headers: List<HeaderField>,
) : EnvelopeSerializationStrategy<T>(kDelegate, headers), KSerializer<T> {
    override fun deserialize(decoder: Decoder): T =
        kDelegate.deserialize(HeaderStrippingDecoder(decoder))

    private inner class HeaderStrippingDecoder(
        private val delegateDecoder: Decoder,
    ) : Decoder by delegateDecoder {
        private var intercepted = false

        override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder {
            if (intercepted) {
                return delegateDecoder.beginStructure(descriptor)
            }
            intercepted = true
            val composite = delegateDecoder.beginStructure(this@EnvelopeSerializer.descriptor)
            return HeaderStrippingCompositeDecoder(composite)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inner class HeaderStrippingCompositeDecoder(
        private val delegateComposite: CompositeDecoder,
    ) : CompositeDecoder {
        private val rootDescriptor: SerialDescriptor
            get() = this@EnvelopeSerializer.descriptor
        private val offset: Int
            get() = headers.size

        override val serializersModule: SerializersModule
            get() = delegateComposite.serializersModule

        override fun decodeSequentially(): Boolean = false

        override fun decodeCollectionSize(descriptor: SerialDescriptor): Int =
            delegateComposite.decodeCollectionSize(rootDescriptor)

        override fun endStructure(descriptor: SerialDescriptor) =
            delegateComposite.endStructure(rootDescriptor)

        override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
            while (true) {
                val index = delegateComposite.decodeElementIndex(rootDescriptor)
                when {
                    index in headers.indices -> {
                        delegateComposite.decodeNullableSerializableElement(
                            rootDescriptor,
                            index,
                            headers[index].nullableDeserializer,
                            null,
                        )
                    }
                    index < 0 -> return index
                    else -> return index - offset
                }
            }
        }

        override fun decodeBooleanElement(descriptor: SerialDescriptor, index: Int): Boolean =
            delegateComposite.decodeBooleanElement(rootDescriptor, index + offset)

        override fun decodeByteElement(descriptor: SerialDescriptor, index: Int): Byte =
            delegateComposite.decodeByteElement(rootDescriptor, index + offset)

        override fun decodeShortElement(descriptor: SerialDescriptor, index: Int): Short =
            delegateComposite.decodeShortElement(rootDescriptor, index + offset)

        override fun decodeIntElement(descriptor: SerialDescriptor, index: Int): Int =
            delegateComposite.decodeIntElement(rootDescriptor, index + offset)

        override fun decodeLongElement(descriptor: SerialDescriptor, index: Int): Long =
            delegateComposite.decodeLongElement(rootDescriptor, index + offset)

        override fun decodeFloatElement(descriptor: SerialDescriptor, index: Int): Float =
            delegateComposite.decodeFloatElement(rootDescriptor, index + offset)

        override fun decodeDoubleElement(descriptor: SerialDescriptor, index: Int): Double =
            delegateComposite.decodeDoubleElement(rootDescriptor, index + offset)

        override fun decodeCharElement(descriptor: SerialDescriptor, index: Int): Char =
            delegateComposite.decodeCharElement(rootDescriptor, index + offset)

        override fun decodeStringElement(descriptor: SerialDescriptor, index: Int): String =
            delegateComposite.decodeStringElement(rootDescriptor, index + offset)

        override fun decodeInlineElement(descriptor: SerialDescriptor, index: Int): Decoder =
            delegateComposite.decodeInlineElement(rootDescriptor, index + offset)

        override fun <E> decodeSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            deserializer: DeserializationStrategy<E>,
            previousValue: E?,
        ): E = delegateComposite.decodeSerializableElement(rootDescriptor, index + offset, deserializer, previousValue)

        override fun <E : Any> decodeNullableSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            deserializer: DeserializationStrategy<E?>,
            previousValue: E?,
        ): E? = delegateComposite.decodeNullableSerializableElement(
            rootDescriptor,
            index + offset,
            deserializer,
            previousValue,
        )
    }
}
