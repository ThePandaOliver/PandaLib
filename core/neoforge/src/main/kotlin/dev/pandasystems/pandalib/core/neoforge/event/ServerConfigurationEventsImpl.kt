package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext
import dev.pandasystems.pandalib.core.neoforge.NeoForgeInit
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent

internal object ServerConfigurationEventsImpl {
    val configurationStart: Event<ServerConfigurationConnectionEventContext> = NeoForgeInit.eventBus.bindEvent(
        convertFromCtx = { ctx -> RegisterConfigurationTasksEvent(ctx.listener) },
        convertToCtx = { event -> ServerConfigurationConnectionEventContext(event.listener) }
    )
}
