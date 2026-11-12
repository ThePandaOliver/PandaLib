package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents

internal object ServerConfigurationEventsImpl {
    val configurationStart: Event<ServerConfigurationConnectionEventContext> =
        ServerConfigurationConnectionEvents.CONFIGURE.bindEvent(
            createListener = { subInvoker ->
                ServerConfigurationConnectionEvents.Configure { handler, _ ->
                    subInvoker(ServerConfigurationConnectionEventContext(handler))
                }
            },
            onInvoke = { _, _ -> }
        )
}
