package dev.pandasystems.pandalib.core.mod

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import java.util.Optional

object LoadedMods {
	@JvmStatic
	val all: Collection<ModInfo>
		get() = CorePlatforms.common.mods.mods

	@JvmStatic
	val ids: Set<String>
		get() = all.mapTo(LinkedHashSet()) { it.id }

	@JvmStatic
	val count: Int
		get() = all.size

	@JvmStatic
	operator fun get(modId: String): ModInfo? = CorePlatforms.common.mods.getMod(modId)

	@JvmStatic
	fun find(modId: String): Optional<ModInfo> = Optional.ofNullable(get(modId))

	@JvmStatic
	fun require(modId: String): ModInfo =
		get(modId) ?: throw NoSuchElementException("Mod '$modId' is not loaded")

	@JvmStatic
	fun isLoaded(modId: String): Boolean = CorePlatforms.common.mods.isLoaded(modId)

	@JvmStatic
	operator fun contains(modId: String): Boolean = isLoaded(modId)
}
