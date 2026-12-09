package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.resources.ResourceKey
import net.minecraft.world.flag.FeatureFlagSet
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.ItemLike

enum class CreativeTabVisibility {
	PARENT_AND_SEARCH_TABS,
	PARENT_TAB_ONLY,
	SEARCH_TAB_ONLY,
}

interface CreativeTabOutput {
	fun accept(
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	)

	fun prepend(
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	)

	fun insertBefore(
		anchor: ItemStack,
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	)

	fun insertAfter(
		anchor: ItemStack,
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	)
}

class CreativeTabModifyEventContext(
	val tab: CreativeModeTab,
	val tabKey: ResourceKey<CreativeModeTab>?,
	val parameters: CreativeModeTab.ItemDisplayParameters,
	private val output: CreativeTabOutput,
) {
	val enabledFeatures: FeatureFlagSet
		get() = parameters.enabledFeatures()

	val hasPermissions: Boolean
		get() = parameters.hasPermissions()

	@JvmOverloads
	fun accept(
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.accept(stack, visibility)
	}

	@JvmOverloads
	fun accept(
		item: ItemLike,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.accept(ItemStack(item), visibility)
	}

	@JvmOverloads
	fun prepend(
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.prepend(stack, visibility)
	}

	@JvmOverloads
	fun prepend(
		item: ItemLike,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.prepend(ItemStack(item), visibility)
	}

	@JvmOverloads
	fun insertBefore(
		anchor: ItemStack,
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.insertBefore(anchor, stack, visibility)
	}

	@JvmOverloads
	fun insertBefore(
		anchor: ItemLike,
		item: ItemLike,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.insertBefore(ItemStack(anchor), ItemStack(item), visibility)
	}

	@JvmOverloads
	fun insertAfter(
		anchor: ItemStack,
		stack: ItemStack,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.insertAfter(anchor, stack, visibility)
	}

	@JvmOverloads
	fun insertAfter(
		anchor: ItemLike,
		item: ItemLike,
		visibility: CreativeTabVisibility = CreativeTabVisibility.PARENT_AND_SEARCH_TABS,
	) {
		output.insertAfter(ItemStack(anchor), ItemStack(item), visibility)
	}
}

object CreativeTabEvents {
	@JvmStatic
	val modifyContents: Event<CreativeTabModifyEventContext>
		get() = CorePlatforms.common.events.modifyCreativeTab

	@JvmStatic
	@JvmOverloads
	fun modifyContents(
		tabKey: ResourceKey<CreativeModeTab>,
		priority: EventPriority = EventPriority.NORMAL,
		listener: EventListener<CreativeTabModifyEventContext>,
	): Subscription = modifyContents.subscribe(priority) { context ->
		if (context.tabKey == tabKey) {
			listener.onEvent(context)
		}
	}
}
