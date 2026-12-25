package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.TagsLoadedEventContext
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.TagsUpdatedEvent

internal object CommonLifecycleEventsImpl {
	val tagsLoaded: Event<TagsLoadedEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<TagsUpdatedEvent, TagsLoadedEventContext>(
		convertToCtx = { event ->
			TagsLoadedEventContext(
				registries = event.registryAccess,
				client = event.updateCause == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED,
			)
		}
	)
}
