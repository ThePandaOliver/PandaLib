package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.codecs.ConfigComment
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SealedSerializationApi
import kotlinx.serialization.SerializationStrategy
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

internal class VersionedSerializer<T>(
    private val delegate: KSerializer<T>,
    private val version: Int,
    private val versionField: String,
    versionComment: String,
) : KSerializer<T> {
    init {
        require(version >= 0) { "Config version must be >= 0, was $version" }
        require(versionField.isNotBlank()) { "Config version field name must not be blank" }
        require(delegate.descriptor.kind == StructureKind.CLASS) {
            "Versioned configs must serialize as a class structure, found ${delegate.descriptor.kind}"
        }
        require(delegate.descriptor.getElementIndex(versionField) == CompositeDecoder.UNKNOWN_NAME) {
            "Config class ${delegate.descriptor.serialName} already declares property '$versionField'"
        }
    }

    override val descriptor: SerialDescriptor = VersionedDescriptor(
        delegate = delegate.descriptor,
        versionField = versionField,
        versionAnnotations = if (versionComment.isNotBlank()) {
            listOf(ConfigComment(*versionComment.lines().toTypedArray()))
        } else {
            emptyList()
        },
    )

    override fun serialize(encoder: Encoder, value: T) {
        delegate.serialize(VersionInjectingEncoder(encoder), value)
    }

    override fun deserialize(decoder: Decoder): T =
        delegate.deserialize(VersionStrippingDecoder(decoder))

    private inner class VersionInjectingEncoder(
        private val delegateEncoder: Encoder,
    ) : Encoder by delegateEncoder {
        private var intercepted = false

        override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
            if (intercepted) {
                return delegateEncoder.beginStructure(descriptor)
            }
            intercepted = true
            val composite = delegateEncoder.beginStructure(this@VersionedSerializer.descriptor)
            composite.encodeIntElement(this@VersionedSerializer.descriptor, 0, version)
            return VersionShiftingCompositeEncoder(composite)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inner class VersionShiftingCompositeEncoder(
        private val delegateComposite: CompositeEncoder,
    ) : CompositeEncoder {
        private val rootDescriptor: SerialDescriptor
            get() = this@VersionedSerializer.descriptor

        override val serializersModule: SerializersModule
            get() = delegateComposite.serializersModule

        override fun endStructure(descriptor: SerialDescriptor) =
            delegateComposite.endStructure(rootDescriptor)

        override fun shouldEncodeElementDefault(descriptor: SerialDescriptor, index: Int): Boolean =
            delegateComposite.shouldEncodeElementDefault(rootDescriptor, index + 1)

        override fun encodeBooleanElement(descriptor: SerialDescriptor, index: Int, value: Boolean) =
            delegateComposite.encodeBooleanElement(rootDescriptor, index + 1, value)

        override fun encodeByteElement(descriptor: SerialDescriptor, index: Int, value: Byte) =
            delegateComposite.encodeByteElement(rootDescriptor, index + 1, value)

        override fun encodeShortElement(descriptor: SerialDescriptor, index: Int, value: Short) =
            delegateComposite.encodeShortElement(rootDescriptor, index + 1, value)

        override fun encodeCharElement(descriptor: SerialDescriptor, index: Int, value: Char) =
            delegateComposite.encodeCharElement(rootDescriptor, index + 1, value)

        override fun encodeIntElement(descriptor: SerialDescriptor, index: Int, value: Int) =
            delegateComposite.encodeIntElement(rootDescriptor, index + 1, value)

        override fun encodeLongElement(descriptor: SerialDescriptor, index: Int, value: Long) =
            delegateComposite.encodeLongElement(rootDescriptor, index + 1, value)

        override fun encodeFloatElement(descriptor: SerialDescriptor, index: Int, value: Float) =
            delegateComposite.encodeFloatElement(rootDescriptor, index + 1, value)

        override fun encodeDoubleElement(descriptor: SerialDescriptor, index: Int, value: Double) =
            delegateComposite.encodeDoubleElement(rootDescriptor, index + 1, value)

        override fun encodeStringElement(descriptor: SerialDescriptor, index: Int, value: String) =
            delegateComposite.encodeStringElement(rootDescriptor, index + 1, value)

        override fun encodeInlineElement(descriptor: SerialDescriptor, index: Int): Encoder =
            delegateComposite.encodeInlineElement(rootDescriptor, index + 1)

        override fun <E> encodeSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            serializer: SerializationStrategy<E>,
            value: E,
        ) = delegateComposite.encodeSerializableElement(rootDescriptor, index + 1, serializer, value)

        override fun <E : Any> encodeNullableSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            serializer: SerializationStrategy<E>,
            value: E?,
        ) = delegateComposite.encodeNullableSerializableElement(rootDescriptor, index + 1, serializer, value)
    }

    private inner class VersionStrippingDecoder(
        private val delegateDecoder: Decoder,
    ) : Decoder by delegateDecoder {
        private var intercepted = false

        override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder {
            if (intercepted) {
                return delegateDecoder.beginStructure(descriptor)
            }
            intercepted = true
            val composite = delegateDecoder.beginStructure(this@VersionedSerializer.descriptor)
            return VersionStrippingCompositeDecoder(composite)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inner class VersionStrippingCompositeDecoder(
        private val delegateComposite: CompositeDecoder,
    ) : CompositeDecoder {
        private val rootDescriptor: SerialDescriptor
            get() = this@VersionedSerializer.descriptor

        private val nullableIntSerializer = Int.serializer().nullable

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
                    index == 0 -> delegateComposite.decodeNullableSerializableElement(
                        rootDescriptor,
                        0,
                        nullableIntSerializer,
                        null,
                    )
                    index < 0 -> return index
                    else -> return index - 1
                }
            }
        }

        override fun decodeBooleanElement(descriptor: SerialDescriptor, index: Int): Boolean =
            delegateComposite.decodeBooleanElement(rootDescriptor, index + 1)

        override fun decodeByteElement(descriptor: SerialDescriptor, index: Int): Byte =
            delegateComposite.decodeByteElement(rootDescriptor, index + 1)

        override fun decodeCharElement(descriptor: SerialDescriptor, index: Int): Char =
            delegateComposite.decodeCharElement(rootDescriptor, index + 1)

        override fun decodeShortElement(descriptor: SerialDescriptor, index: Int): Short =
            delegateComposite.decodeShortElement(rootDescriptor, index + 1)

        override fun decodeIntElement(descriptor: SerialDescriptor, index: Int): Int =
            delegateComposite.decodeIntElement(rootDescriptor, index + 1)

        override fun decodeLongElement(descriptor: SerialDescriptor, index: Int): Long =
            delegateComposite.decodeLongElement(rootDescriptor, index + 1)

        override fun decodeFloatElement(descriptor: SerialDescriptor, index: Int): Float =
            delegateComposite.decodeFloatElement(rootDescriptor, index + 1)

        override fun decodeDoubleElement(descriptor: SerialDescriptor, index: Int): Double =
            delegateComposite.decodeDoubleElement(rootDescriptor, index + 1)

        override fun decodeStringElement(descriptor: SerialDescriptor, index: Int): String =
            delegateComposite.decodeStringElement(rootDescriptor, index + 1)

        override fun decodeInlineElement(descriptor: SerialDescriptor, index: Int): Decoder =
            delegateComposite.decodeInlineElement(rootDescriptor, index + 1)

        override fun <E> decodeSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            deserializer: DeserializationStrategy<E>,
            previousValue: E?,
        ): E = delegateComposite.decodeSerializableElement(rootDescriptor, index + 1, deserializer, previousValue)

        override fun <E : Any> decodeNullableSerializableElement(
            descriptor: SerialDescriptor,
            index: Int,
            deserializer: DeserializationStrategy<E?>,
            previousValue: E?,
        ): E? = delegateComposite.decodeNullableSerializableElement(
            rootDescriptor,
            index + 1,
            deserializer,
            previousValue,
        )
    }

    @OptIn(ExperimentalSerializationApi::class, SealedSerializationApi::class)
    private class VersionedDescriptor(
        private val delegate: SerialDescriptor,
        private val versionField: String,
        private val versionAnnotations: List<Annotation>,
    ) : SerialDescriptor {
        private val intDescriptor: SerialDescriptor = Int.serializer().descriptor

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
            get() = delegate.elementsCount + 1

        override fun getElementName(index: Int): String =
            if (index == 0) versionField else delegate.getElementName(index - 1)

        override fun getElementIndex(name: String): Int =
            if (name == versionField) {
                0
            } else {
                delegate.getElementIndex(name).let { index ->
                    if (index == CompositeDecoder.UNKNOWN_NAME) index else index + 1
                }
            }

        override fun getElementAnnotations(index: Int): List<Annotation> =
            if (index == 0) versionAnnotations else delegate.getElementAnnotations(index - 1)

        override fun getElementDescriptor(index: Int): SerialDescriptor =
            if (index == 0) intDescriptor else delegate.getElementDescriptor(index - 1)

        override fun isElementOptional(index: Int): Boolean =
            if (index == 0) true else delegate.isElementOptional(index - 1)
    }
}
