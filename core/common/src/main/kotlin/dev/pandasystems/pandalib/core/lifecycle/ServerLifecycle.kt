package dev.pandasystems.pandalib.core.lifecycle

import dev.pandasystems.pandalib.core.event.ServerLifecycleEvents
import net.minecraft.server.MinecraftServer

object ServerLifecycle {
	var instance: MinecraftServer? = null
		internal set

	internal fun initialize() {
		ServerLifecycleEvents.started.subscribe { context ->
			instance = context.server
		}
		ServerLifecycleEvents.stopped.subscribe { context ->
			if (instance === context.server)
				instance = null
		}
	}
}