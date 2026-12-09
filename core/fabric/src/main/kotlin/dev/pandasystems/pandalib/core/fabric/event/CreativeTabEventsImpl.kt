package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.CreativeTabModifyEventContext
import dev.pandasystems.pandalib.core.event.CreativeTabOutput
import dev.pandasystems.pandalib.core.event.CreativeTabVisibility
import dev.pandasystems.pandalib.core.event.Event
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents as FabricCreativeModeTabEvents
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTabOutput
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack

internal object CreativeTabEventsImpl {
	val modifyContents: Event<CreativeTabModifyEventContext> =
		FabricCreativeModeTabEvents.MODIFY_OUTPUT_ALL.bindEvent(
			createListener = { invoker ->
				FabricCreativeModeTabEvents.ModifyOutputAll { tab, output ->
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
				invoker.modifyOutput(ctx.tab, FabricCreativeModeTabOutput(ctx.parameters, displayStacks, searchStacks))
			},
		)

	private fun CreativeTabVisibility.toVanilla(): CreativeModeTab.TabVisibility = when (this) {
		CreativeTabVisibility.PARENT_AND_SEARCH_TABS -> CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS
		CreativeTabVisibility.PARENT_TAB_ONLY -> CreativeModeTab.TabVisibility.PARENT_TAB_ONLY
		CreativeTabVisibility.SEARCH_TAB_ONLY -> CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY
	}

	private class FabricTabOutputAdapter(
		private val delegate: FabricCreativeModeTabOutput,
	) : CreativeTabOutput {
		override fun accept(stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.accept(stack, visibility.toVanilla())
		}

		override fun prepend(stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.prepend(stack, visibility.toVanilla())
		}

		override fun insertBefore(anchor: ItemStack, stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.insertBefore(anchor, listOf(stack), visibility.toVanilla())
		}

		override fun insertAfter(anchor: ItemStack, stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.insertAfter(anchor, listOf(stack), visibility.toVanilla())
		}
	}
}
