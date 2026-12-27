package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.DefaultItemComponentModifier
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ItemComponentInitializer
import dev.pandasystems.pandalib.core.event.ItemPredicate
import dev.pandasystems.pandalib.core.event.ModifyDefaultItemComponentsEventContext
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents as FabricDefaultItemComponentEvents
import net.minecraft.core.HolderLookup
import net.minecraft.core.RegistryAccess
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.Item
import net.minecraft.world.level.ItemLike
import java.util.function.BiConsumer
import java.util.function.Predicate

internal object ItemComponentEventsImpl {
	val modifyDefaultComponents: Event<ModifyDefaultItemComponentsEventContext> =
		FabricDefaultItemComponentEvents.MODIFY.bindEvent(
			createListener = { invoker ->
				FabricDefaultItemComponentEvents.ModifyCallback { context ->
					val registries: HolderLookup.Provider = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)
					invoker(
						ModifyDefaultItemComponentsEventContext(
							object : DefaultItemComponentModifier {
								override fun modify(item: ItemLike, modifier: ItemComponentInitializer) {
									context.modify(
										item.asItem(),
										java.util.function.Consumer { builder ->
											modifier.modify(builder, registries, item.asItem())
										},
									)
								}

								override fun modifyMatching(
									predicate: ItemPredicate,
									modifier: ItemComponentInitializer,
								) {
									context.modify(
										Predicate<Item> { item -> predicate.test(item) },
										BiConsumer { builder, targetItem ->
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
						modifier = { builder, _, item -> modifyConsumer.accept(builder, item) },
					)
				}
			},
		)
}
