package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.HolderLookup
import net.minecraft.core.component.DataComponentMap
import net.minecraft.world.item.Item
import net.minecraft.world.level.ItemLike

fun interface DataComponentMapModifier {
	fun modify(builder: DataComponentMap.Builder)
}

fun interface ItemComponentInitializer {
	fun modify(builder: DataComponentMap.Builder, registries: HolderLookup.Provider, item: Item)
}

fun interface ItemPredicate {
	fun test(item: Item): Boolean
}

interface DefaultItemComponentModifier {
	fun modify(item: ItemLike, modifier: ItemComponentInitializer)
	fun modifyMatching(predicate: ItemPredicate, modifier: ItemComponentInitializer)
}

class ModifyDefaultItemComponentsEventContext(
	private val delegate: DefaultItemComponentModifier,
) {
	fun modify(item: ItemLike, modifier: DataComponentMapModifier) {
		delegate.modify(item) { builder, _, _ -> modifier.modify(builder) }
	}

	fun modifyWithContext(item: ItemLike, modifier: ItemComponentInitializer) {
		delegate.modify(item, modifier)
	}

	fun modifyMatching(predicate: ItemPredicate, modifier: DataComponentMapModifier) {
		delegate.modifyMatching(predicate) { builder, _, _ -> modifier.modify(builder) }
	}

	fun modifyMatchingWithContext(predicate: ItemPredicate, modifier: ItemComponentInitializer) {
		delegate.modifyMatching(predicate, modifier)
	}
}

object ItemComponentEvents {
	@JvmStatic
	val modifyDefaultComponents: Event<ModifyDefaultItemComponentsEventContext>
		get() = CorePlatforms.common.events.modifyDefaultItemComponents
}
