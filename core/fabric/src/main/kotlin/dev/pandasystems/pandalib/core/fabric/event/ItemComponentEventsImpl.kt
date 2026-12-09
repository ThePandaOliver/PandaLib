package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.DefaultItemComponentModifier
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ItemComponentInitializer
import dev.pandasystems.pandalib.core.event.ItemPredicate
import dev.pandasystems.pandalib.core.event.ModifyDefaultItemComponentsEventContext
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents as FabricDefaultItemComponentEvents
import net.minecraft.world.item.Item
import net.minecraft.world.level.ItemLike
import java.util.function.Predicate

internal object ItemComponentEventsImpl {
	val modifyDefaultComponents: Event<ModifyDefaultItemComponentsEventContext> =
		FabricDefaultItemComponentEvents.MODIFY.bindEvent(
			createListener = { invoker ->
				FabricDefaultItemComponentEvents.ModifyCallback { context ->
					invoker(
						ModifyDefaultItemComponentsEventContext(
							object : DefaultItemComponentModifier {
								override fun modify(item: ItemLike, modifier: ItemComponentInitializer) {
									context.modify(
										item.asItem(),
										FabricDefaultItemComponentEvents.ModifyConsumer { builder, registries, targetItem ->
											modifier.modify(builder, registries, targetItem)
										},
									)
								}

								override fun modifyMatching(
									predicate: ItemPredicate,
									modifier: ItemComponentInitializer,
								) {
									context.modify(
										Predicate<Item> { item -> predicate.test(item) },
										FabricDefaultItemComponentEvents.ModifyConsumer { builder, registries, targetItem ->
											modifier.modify(builder, registries, targetItem)
										},
									)
								}
							}
						)
					)
				}
			},
			onInvoke = { ctx, invoker ->
				invoker.modify { predicate, modifyConsumer ->
					ctx.modifyMatchingWithContext(
						predicate = { item -> predicate.test(item) },
						modifier = { builder, registries, item -> modifyConsumer.modify(builder, registries, item) },
					)
				}
			},
		)
}
