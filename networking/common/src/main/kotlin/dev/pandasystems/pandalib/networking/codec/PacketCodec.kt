package dev.pandasystems.pandalib.networking.codec

interface PacketCodec<T> {
    fun encode(value: T): ByteArray
    fun decode(bytes: ByteArray): T
}