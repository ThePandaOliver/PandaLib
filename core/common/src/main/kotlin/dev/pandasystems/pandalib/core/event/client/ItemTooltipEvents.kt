package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag

class ItemTooltipEventContext @JvmOverloads constructor(
	val stack: ItemStack,
	val context: Item.TooltipContext,
	val flag: TooltipFlag,
	val lines: MutableList<Component>,
	val player: Player? = null,
)

object ItemTooltipEvents {
	@JvmStatic
	val tooltip: Event<ItemTooltipEventContext>
		get() = CorePlatforms.client.events.itemTooltip
}
