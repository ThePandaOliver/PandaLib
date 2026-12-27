package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext
import dev.pandasystems.pandalib.core.forge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.TickEvent

internal object ClientTickEventsImpl {
	val preClientTick: Event<ClientTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.ClientTickEvent, ClientTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.START) return@bindFilteredEvent null
				ClientTickEventContext(Minecraft.getInstance())
			},
		)

	val postClientTick: Event<ClientTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.ClientTickEvent, ClientTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.END) return@bindFilteredEvent null
				ClientTickEventContext(Minecraft.getInstance())
			},
		)

	val preClientLevelTick: Event<ClientLevelTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.LevelTickEvent, ClientLevelTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.START) return@bindFilteredEvent null
				val clientLevel = event.level as? ClientLevel ?: return@bindFilteredEvent null
				ClientLevelTickEventContext(clientLevel)
			},
		)

	val postClientLevelTick: Event<ClientLevelTickEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<TickEvent.LevelTickEvent, ClientLevelTickEventContext>(
			convertToCtx = { event ->
				if (event.phase != TickEvent.Phase.END) return@bindFilteredEvent null
				val clientLevel = event.level as? ClientLevel ?: return@bindFilteredEvent null
				ClientLevelTickEventContext(clientLevel)
			},
		)
}
