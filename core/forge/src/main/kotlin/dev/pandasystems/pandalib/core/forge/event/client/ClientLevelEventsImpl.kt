package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.forge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.level.LevelEvent

internal object ClientLevelEventsImpl {
	val levelLoad: Event<ClientLevelEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<LevelEvent.Load, ClientLevelEventContext>(
			convertToCtx = { event ->
				val clientLevel = event.level as? ClientLevel ?: return@bindFilteredEvent null
				ClientLevelEventContext(Minecraft.getInstance(), clientLevel)
			},
			onInvoke = { ctx ->
				MinecraftForge.EVENT_BUS.post(LevelEvent.Load(ctx.level))
				ctx
			}
		)
}
