package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.CreativeTabModifyEventContext
import dev.pandasystems.pandalib.core.event.CreativeTabOutput
import dev.pandasystems.pandalib.core.event.CreativeTabVisibility
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent

internal object CreativeTabEventsImpl {
	val modifyContents: Event<CreativeTabModifyEventContext> = event()

	internal fun onBuildCreativeModeTabContents(event: BuildCreativeModeTabContentsEvent) {
		modifyContents.invoke(
			CreativeTabModifyEventContext(
				tab = event.tab,
				tabKey = event.tabKey,
				parameters = event.parameters,
				output = NeoForgeTabOutputAdapter(event),
			)
		)
	}

	private fun CreativeTabVisibility.toVanilla(): CreativeModeTab.TabVisibility = when (this) {
		CreativeTabVisibility.PARENT_AND_SEARCH_TABS -> CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS
		CreativeTabVisibility.PARENT_TAB_ONLY -> CreativeModeTab.TabVisibility.PARENT_TAB_ONLY
		CreativeTabVisibility.SEARCH_TAB_ONLY -> CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY
	}

	private class NeoForgeTabOutputAdapter(
		private val delegate: BuildCreativeModeTabContentsEvent,
	) : CreativeTabOutput {
		override fun accept(stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.accept(stack, visibility.toVanilla())
		}

		override fun prepend(stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.insertFirst(stack, visibility.toVanilla())
		}

		override fun insertBefore(anchor: ItemStack, stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.insertBefore(anchor, stack, visibility.toVanilla())
		}

		override fun insertAfter(anchor: ItemStack, stack: ItemStack, visibility: CreativeTabVisibility) {
			delegate.insertAfter(anchor, stack, visibility.toVanilla())
		}
	}
}
