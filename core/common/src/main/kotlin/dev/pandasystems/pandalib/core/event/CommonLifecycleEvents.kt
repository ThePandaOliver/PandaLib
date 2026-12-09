package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.RegistryAccess

data class TagsLoadedEventContext(
	val registries: RegistryAccess,
	val client: Boolean,
)

object CommonLifecycleEvents {
	@JvmStatic
	val tagsLoaded: Event<TagsLoadedEventContext>
		get() = CorePlatforms.common.events.tagsLoaded
}
