package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext
import dev.pandasystems.pandalib.core.neoforge.event.bindEvent
import dev.pandasystems.pandalib.core.neoforge.event.bindFilteredEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.neoforged.neoforge.client.event.ClientTickEvent
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.LevelTickEvent

internal object ClientTickEventsImpl {
	val preClientTick: Event<ClientTickEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ClientTickEventContext(Minecraft.getInstance()) },
		convertFromCtx = { ClientTickEvent.Pre() }
	)

	val postClientTick: Event<ClientTickEventContext> = NeoForge.EVENT_BUS.bindEvent(
		convertToCtx = { ClientTickEventContext(Minecraft.getInstance()) },
		convertFromCtx = { ClientTickEvent.Post() }
	)

	val preClientLevelTick: Event<ClientLevelTickEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<LevelTickEvent.Pre, ClientLevelTickEventContext>(
			convertToCtx = { event ->
				val clientLevel = event.level as? ClientLevel ?: return@bindFilteredEvent null
				ClientLevelTickEventContext(clientLevel)
			},
			onInvoke = { ctx ->
				NeoForge.EVENT_BUS.post(LevelTickEvent.Pre({ true }, ctx.level))
				ctx
			}
		)

	val postClientLevelTick: Event<ClientLevelTickEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<LevelTickEvent.Post, ClientLevelTickEventContext>(
			convertToCtx = { event ->
				val clientLevel = event.level as? ClientLevel ?: return@bindFilteredEvent null
				ClientLevelTickEventContext(clientLevel)
			},
			onInvoke = { ctx ->
				NeoForge.EVENT_BUS.post(LevelTickEvent.Post({ true }, ctx.level))
				ctx
			}
		)
}
