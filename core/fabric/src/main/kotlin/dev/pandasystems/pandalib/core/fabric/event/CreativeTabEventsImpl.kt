package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.CreativeTabModifyEventContext
import dev.pandasystems.pandalib.core.event.CreativeTabOutput
import dev.pandasystems.pandalib.core.event.CreativeTabVisibility
import dev.pandasystems.pandalib.core.event.Event
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack

internal object CreativeTabEventsImpl {
	val modifyContents: Event<CreativeTabModifyEventContext> =
		ItemGroupEvents.MODIFY_ENTRIES_ALL.bindEvent(
			createListener = { invoker ->
				ItemGroupEvents.ModifyEntriesAll { tab, output ->
					val tabKey = BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(tab).orElse(null)
					invoker(
						CreativeTabModifyEventContext(
							tab = tab,
							tabKey = tabKey,
							parameters = output.context,
							output = FabricTabOutputAdapter(output),
						)
					)
				}
			},
			onInvoke = { ctx, invoker ->
				val displayStacks = mutableListOf<ItemStack>()
				val searchStacks = mutableListOf<ItemStack>()
				invoker.modifyEntries(ctx.tab, FabricItemGroupEntries(ctx.parameters, displayStacks, searchStacks))
			},
		)

	private fun CreativeTabVisibility.toVanilla(): CreativeModeTab.TabVisibility = when (this) {
		CreativeTabVisibility.PARENT_AND_SEARCH_TABS -> CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS
		CreativeTabVisibility.PARENT_TAB_ONLY -> CreativeModeTab.TabVisibility.PARENT_TAB_ONLY
		CreativeTabVisibility.SEARCH_TAB_ONLY -> CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY
	}

	private class FabricTabOutputAdapter(
		private val delegate: FabricItemGroupEntries,
	) : CreativeTabOutput {
		override fun accept(stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.accept(stack, visibility.toVanilla())
		}

		override fun prepend(stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.prepend(stack, visibility.toVanilla())
		}

		override fun insertBefore(anchor: ItemStack, stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.addBefore(anchor, listOf(stack), visibility.toVanilla())
		}

		override fun insertAfter(anchor: ItemStack, stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.addAfter(anchor, listOf(stack), visibility.toVanilla())
		}
	}
}
