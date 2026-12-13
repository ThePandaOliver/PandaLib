package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SealedSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.encoding.Encoder
import java.util.*

internal fun <T> withConfigComments(
    serializer: SerializationStrategy<T>,
    annotationFactory: (List<String>) -> Annotation,
): SerializationStrategy<T> = serializer.withConfigCommentsIfSupported(annotationFactory)

private class CommentMappingSerializer<T>(
    private val delegate: SerializationStrategy<T>,
    private val annotationFactory: (List<String>) -> Annotation,
) : SerializationStrategy<T> {
    override val descriptor: SerialDescriptor = delegate.descriptor.withConfigComments(annotationFactory)

    override fun serialize(encoder: Encoder, value: T) {
        delegate.serialize(CommentMappingEncoder(encoder, annotationFactory), value)
    }
}

private class CommentMappingEncoder(
    private val delegate: Encoder,
    private val annotationFactory: (List<String>) -> Annotation,
) : Encoder by delegate {
    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
        val mapped = descriptor.withConfigComments(annotationFactory)
        return CommentMappingCompositeEncoder(
            delegate = delegate.beginStructure(mapped),
            sourceDescriptor = descriptor,
            mappedDescriptor = mapped,
            annotationFactory = annotationFactory,
        )
    }

    override fun encodeInline(descriptor: SerialDescriptor): Encoder =
        CommentMappingEncoder(delegate.encodeInline(descriptor.withConfigComments(annotationFactory)), annotationFactory)
}

@OptIn(ExperimentalSerializationApi::class)
private class CommentMappingCompositeEncoder(
    private val delegate: CompositeEncoder,
    private val sourceDescriptor: SerialDescriptor,
    private val mappedDescriptor: SerialDescriptor,
    private val annotationFactory: (List<String>) -> Annotation,
) : CompositeEncoder by delegate {
    private fun SerialDescriptor.mapped(): SerialDescriptor =
        if (this === sourceDescriptor) mappedDescriptor else withConfigComments(annotationFactory)

    override fun endStructure(descriptor: SerialDescriptor) = delegate.endStructure(descriptor.mapped())

    override fun shouldEncodeElementDefault(descriptor: SerialDescriptor, index: Int): Boolean =
        delegate.shouldEncodeElementDefault(descriptor.mapped(), index)

    override fun encodeBooleanElement(descriptor: SerialDescriptor, index: Int, value: Boolean) =
        delegate.encodeBooleanElement(descriptor.mapped(), index, value)

    override fun encodeByteElement(descriptor: SerialDescriptor, index: Int, value: Byte) =
        delegate.encodeByteElement(descriptor.mapped(), index, value)

    override fun encodeCharElement(descriptor: SerialDescriptor, index: Int, value: Char) =
        delegate.encodeCharElement(descriptor.mapped(), index, value)

    override fun encodeShortElement(descriptor: SerialDescriptor, index: Int, value: Short) =
        delegate.encodeShortElement(descriptor.mapped(), index, value)

    override fun encodeIntElement(descriptor: SerialDescriptor, index: Int, value: Int) =
        delegate.encodeIntElement(descriptor.mapped(), index, value)

    override fun encodeLongElement(descriptor: SerialDescriptor, index: Int, value: Long) =
        delegate.encodeLongElement(descriptor.mapped(), index, value)

    override fun encodeFloatElement(descriptor: SerialDescriptor, index: Int, value: Float) =
        delegate.encodeFloatElement(descriptor.mapped(), index, value)

    override fun encodeDoubleElement(descriptor: SerialDescriptor, index: Int, value: Double) =
        delegate.encodeDoubleElement(descriptor.mapped(), index, value)

    override fun encodeStringElement(descriptor: SerialDescriptor, index: Int, value: String) =
        delegate.encodeStringElement(descriptor.mapped(), index, value)

    override fun encodeInlineElement(descriptor: SerialDescriptor, index: Int): Encoder =
        CommentMappingEncoder(delegate.encodeInlineElement(descriptor.mapped(), index), annotationFactory)

    override fun <T> encodeSerializableElement(
        descriptor: SerialDescriptor,
        index: Int,
        serializer: SerializationStrategy<T>,
        value: T,
    ) = delegate.encodeSerializableElement(
        descriptor.mapped(),
        index,
        serializer.withConfigCommentsIfSupported(annotationFactory),
        value,
    )

    override fun <T : Any> encodeNullableSerializableElement(
        descriptor: SerialDescriptor,
        index: Int,
        serializer: SerializationStrategy<T>,
        value: T?,
    ) = delegate.encodeNullableSerializableElement(
        descriptor.mapped(),
        index,
        serializer.withConfigCommentsIfSupported(annotationFactory),
        value,
    )
}

@OptIn(SealedSerializationApi::class)
private fun SerialDescriptor.withConfigComments(annotationFactory: (List<String>) -> Annotation): SerialDescriptor =
    if (!containsConfigComment()) {
        this
    } else {
        object : SerialDescriptor by this {
            override fun getElementAnnotations(index: Int): List<Annotation> {
                val annotations = this@withConfigComments.getElementAnnotations(index)
                val comment = annotations.filterIsInstance<ConfigComment>().singleOrNull() ?: return annotations
                return annotations + annotationFactory(comment.lines.toList())
            }
        }
    }

private fun SerialDescriptor.containsConfigComment(
    visited: MutableSet<SerialDescriptor> =
        Collections.newSetFromMap(IdentityHashMap()),
): Boolean {
    if (!visited.add(this)) return false

    return (0 until elementsCount).any { index ->
        getElementAnnotations(index).any { it is ConfigComment } ||
            getElementDescriptor(index).containsConfigComment(visited)
    }
}

@OptIn(ExperimentalSerializationApi::class)
private fun <T> SerializationStrategy<T>.withConfigCommentsIfSupported(
    annotationFactory: (List<String>) -> Annotation,
): SerializationStrategy<T> =
    if (
        descriptor.kind is PolymorphicKind ||
        descriptor.kind == SerialKind.CONTEXTUAL ||
        !descriptor.containsConfigComment()
    ) {
        this
    } else {
        CommentMappingSerializer(this, annotationFactory)
    }
