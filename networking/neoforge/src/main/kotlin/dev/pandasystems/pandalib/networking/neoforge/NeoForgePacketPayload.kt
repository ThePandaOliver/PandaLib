package dev.pandasystems.pandalib.networking.neoforge

import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import dev.pandasystems.pandalib.core.handles.Identifier

internal class NeoForgePacketPayload(
    private val payloadType: CustomPacketPayload.Type<NeoForgePacketPayload>,
    val data: ByteArray,
) : CustomPacketPayload {
    init {
        require(data.size <= MAX_DATA_SIZE) {
            "Packet payloads cannot exceed $MAX_DATA_SIZE bytes."
        }
    }

    override fun type(): CustomPacketPayload.Type<NeoForgePacketPayload> = payloadType

    companion object {
        const val MAX_DATA_SIZE: Int = 1_048_576

        fun type(id: Identifier): CustomPacketPayload.Type<NeoForgePacketPayload> =
            CustomPacketPayload.Type(id)

        // Generic over the buffer type: play uses RegistryFriendlyByteBuf, configuration uses plain FriendlyByteBuf.
        fun <B : FriendlyByteBuf> codec(
            payloadType: CustomPacketPayload.Type<NeoForgePacketPayload>,
        ): StreamCodec<B, NeoForgePacketPayload> = StreamCodec.of(
            { buffer, payload -> buffer.writeByteArray(payload.data) },
            { buffer -> NeoForgePacketPayload(payloadType, buffer.readByteArray(MAX_DATA_SIZE)) },
        )
    }
}
