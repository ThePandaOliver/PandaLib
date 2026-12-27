package dev.pandasystems.pandalib.networking.forge

import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.network.FriendlyByteBuf

internal class NeoForgePacketPayload(
    val id: Identifier,
    val data: ByteArray,
) {
    init {
        require(data.size <= MAX_DATA_SIZE) {
            "Packet payloads cannot exceed $MAX_DATA_SIZE bytes."
        }
    }

    fun encode(buffer: FriendlyByteBuf) {
        buffer.writeResourceLocation(id)
        buffer.writeByteArray(data)
    }

    companion object {
        const val MAX_DATA_SIZE: Int = 1_048_576

        fun decode(buffer: FriendlyByteBuf): NeoForgePacketPayload {
            val id = buffer.readResourceLocation()
            val data = buffer.readByteArray(MAX_DATA_SIZE)
            return NeoForgePacketPayload(id, data)
        }
    }
}
