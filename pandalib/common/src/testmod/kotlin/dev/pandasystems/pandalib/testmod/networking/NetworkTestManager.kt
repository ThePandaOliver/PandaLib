package dev.pandasystems.pandalib.testmod.networking

import dev.pandasystems.pandalib.core.event.ServerPlayerEvents
import dev.pandasystems.pandalib.networking.PlayNetworkManager
import java.util.concurrent.atomic.AtomicBoolean

object NetworkTestManager {
    val playNetworkPassed = AtomicBoolean(false)

    fun registerHandlers() {
        // --- PLAY PHASE TEST ---
        PlayNetworkManager.registerPayload(TestPackets.PLAY_PING)

        PlayNetworkManager.register(TestPackets.PLAY_PONG) { ctx, packet ->
            println("[TestMod] Server received play pong from player: ${ctx.player.scoreboardName}")
            if (packet.message == "play_pong_ack") {
                playNetworkPassed.set(true)
                println(">>> ALL NETWORK TESTS PASSED SUCCESSFULLY! <<<")
            }
        }

        ServerPlayerEvents.playerServerJoin.subscribe { ctx ->
            PlayNetworkManager.sendToPlayer(ctx.player, TestPackets.PLAY_PING, PingPayload(42L, "hello_from_server"))
        }
    }
}
