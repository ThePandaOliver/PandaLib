package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.DefaultItemComponentModifier
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ItemComponentInitializer
import dev.pandasystems.pandalib.core.event.ItemPredicate
import dev.pandasystems.pandalib.core.event.ModifyDefaultItemComponentsEventContext
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.world.level.ItemLike
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent

internal object ItemComponentEventsImpl {
	val modifyDefaultComponents: Event<ModifyDefaultItemComponentsEventContext> = event()

	internal fun onModifyDefaultComponents(event: ModifyDefaultComponentsEvent) {
		modifyDefaultComponents.invoke(
			ModifyDefaultItemComponentsEventContext(
				object : DefaultItemComponentModifier {
					override fun modify(item: ItemLike, modifier: ItemComponentInitializer) {
						event.modify(
							item,
							ModifyDefaultComponentsEvent.Initializer { builder, registries, targetItem ->
								modifier.modify(builder, registries, targetItem)
							},
						)
					}

					override fun modifyMatching(predicate: ItemPredicate, modifier: ItemComponentInitializer) {
						event.modifyMatching(
							{ item, _ -> predicate.test(item) },
							ModifyDefaultComponentsEvent.Initializer { builder, registries, targetItem ->
								modifier.modify(builder, registries, targetItem)
							},
						)
					}
				}
			)
		)
	}
}
