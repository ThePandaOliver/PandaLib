package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.DefaultItemComponentModifier
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ItemComponentInitializer
import dev.pandasystems.pandalib.core.event.ItemPredicate
import dev.pandasystems.pandalib.core.event.ModifyDefaultItemComponentsEventContext
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.core.RegistryAccess
import net.minecraft.core.component.DataComponentMap
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponentType
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.Item
import net.minecraft.world.level.ItemLike
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent
import java.util.function.Consumer
import java.util.function.Predicate

internal object ItemComponentEventsImpl {
	val modifyDefaultComponents: Event<ModifyDefaultItemComponentsEventContext> = event()

	internal fun onModifyDefaultComponents(event: ModifyDefaultComponentsEvent) {
		val registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)
		modifyDefaultComponents.invoke(
			ModifyDefaultItemComponentsEventContext(
				object : DefaultItemComponentModifier {
					override fun modify(item: ItemLike, modifier: ItemComponentInitializer) {
						val targetItem = item.asItem()
						event.modify(
							targetItem,
							Consumer { patchBuilder ->
								applyToPatch(patchBuilder, registries, targetItem, modifier)
							},
						)
					}

					override fun modifyMatching(predicate: ItemPredicate, modifier: ItemComponentInitializer) {
						for (item in BuiltInRegistries.ITEM) {
							if (predicate.test(item)) {
								event.modify(
									item,
									Consumer { patchBuilder ->
										applyToPatch(patchBuilder, registries, item, modifier)
									},
								)
							}
						}
					}
				}
			)
		)
	}

	@Suppress("UNCHECKED_CAST")
	private fun applyToPatch(
		patchBuilder: DataComponentPatch.Builder,
		registries: RegistryAccess,
		item: Item,
		modifier: ItemComponentInitializer,
	) {
		val mapBuilder = DataComponentMap.builder()
		modifier.modify(mapBuilder, registries, item)
		for (typed in mapBuilder.build()) {
			patchBuilder.set(typed.type() as DataComponentType<Any>, typed.value())
		}
	}
}
