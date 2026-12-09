package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.neoforge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.level.LevelEvent

internal object ClientLevelEventsImpl {
	val levelLoad: Event<ClientLevelEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<LevelEvent.Load, ClientLevelEventContext>(
			convertToCtx = { event ->
				val clientLevel = event.level as? ClientLevel ?: return@bindFilteredEvent null
				ClientLevelEventContext(Minecraft.getInstance(), clientLevel)
			},
			onInvoke = { ctx ->
				NeoForge.EVENT_BUS.post(LevelEvent.Load(ctx.level))
				ctx
			}
		)
}
