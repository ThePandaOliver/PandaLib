package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.MenuScreenFactory
import dev.pandasystems.pandalib.core.event.client.MenuScreenRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterMenuScreensEventContext
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.client.gui.screens.MenuScreens
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.MenuType
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent

internal object MenuScreenEventsImpl {
	val registerMenuScreens: Event<RegisterMenuScreensEventContext> = event()

	internal fun onClientSetup(event: FMLClientSetupEvent) {
		event.enqueueWork {
			registerMenuScreens.invoke(
				RegisterMenuScreensEventContext(
					object : MenuScreenRegistrar {
						override fun <M : AbstractContainerMenu, U> register(
							menuType: MenuType<out M>,
							factory: MenuScreenFactory<M, U>,
						) where U : Screen, U : MenuAccess<M> {
							MenuScreens.register(
								menuType,
								MenuScreens.ScreenConstructor<M, U> { menu, inventory, title ->
									factory.create(menu, inventory, title)
								},
							)
						}
					}
				)
			)
		}
	}
}
