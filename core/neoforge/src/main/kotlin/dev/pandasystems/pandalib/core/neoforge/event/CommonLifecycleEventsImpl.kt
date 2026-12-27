package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.TagsLoadedEventContext
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.TagsUpdatedEvent

internal object CommonLifecycleEventsImpl {
	val tagsLoaded: Event<TagsLoadedEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<TagsUpdatedEvent, TagsLoadedEventContext>(
		convertToCtx = { event ->
			TagsLoadedEventContext(
				registries = event.registryAccess,
				client = event.updateCause == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED,
			)
		}
	)
}
