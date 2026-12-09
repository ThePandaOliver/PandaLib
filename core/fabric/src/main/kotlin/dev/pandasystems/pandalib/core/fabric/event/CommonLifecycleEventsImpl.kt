package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.TagsLoadedEventContext
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents as FabricCommonLifecycleEvents

internal object CommonLifecycleEventsImpl {
	val tagsLoaded: Event<TagsLoadedEventContext> = FabricCommonLifecycleEvents.TAGS_LOADED.bindEvent(
		createListener = { subInvoker ->
			FabricCommonLifecycleEvents.TagsLoaded { registries, client ->
				subInvoker(TagsLoadedEventContext(registries, client))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onTagsLoaded(ctx.registries, ctx.client)
		}
	)
}
