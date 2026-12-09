package dev.pandasystems.pandalib.core.neoforge.event.client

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
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent

internal object MenuScreenEventsImpl {
	val registerMenuScreens: Event<RegisterMenuScreensEventContext> = event()

	internal fun onRegisterMenuScreens(event: RegisterMenuScreensEvent) {
		registerMenuScreens.invoke(
			RegisterMenuScreensEventContext(
				object : MenuScreenRegistrar {
					override fun <M : AbstractContainerMenu, U> register(
						menuType: MenuType<out M>,
						factory: MenuScreenFactory<M, U>,
					) where U : Screen, U : MenuAccess<M> {
						event.register(
							menuType,
							MenuScreens.ScreenConstructor { menu, inventory, title ->
								factory.create(menu, inventory, title)
							},
						)
					}
				}
			)
		)
	}
}
