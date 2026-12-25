package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.event.event
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.multiplayer.ClientLevel

internal object ClientLevelEventsImpl {
	private var lastLevel: ClientLevel? = null

	val levelLoad: Event<ClientLevelEventContext> = event<ClientLevelEventContext>().also { evt ->
		ClientTickEvents.END_CLIENT_TICK.register { client ->
			val current = client.level
			if (current != null && current !== lastLevel) {
				lastLevel = current
				evt.invoke(ClientLevelEventContext(client, current))
			} else if (current == null) {
				lastLevel = null
			}
		}
	}
}
