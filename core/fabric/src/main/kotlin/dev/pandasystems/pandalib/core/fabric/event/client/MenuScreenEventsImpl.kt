package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.event.client.MenuScreenFactory
import dev.pandasystems.pandalib.core.event.client.MenuScreenRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterMenuScreensEventContext
import net.minecraft.client.core.registries.BuiltInClientRegistries
import net.minecraft.client.core.registries.ClientRegistries
import net.minecraft.client.gui.screens.MenuScreens
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceKey
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.MenuType

internal object MenuScreenEventsImpl {
	private val registrar = object : MenuScreenRegistrar {
		override fun <M : AbstractContainerMenu, U> register(
			menuType: MenuType<out M>,
			factory: MenuScreenFactory<M, U>,
		) where U : Screen, U : MenuAccess<M> {
			val key = BuiltInRegistries.MENU.getKey(menuType)
				?: error("Unregistered menu type: $menuType")
			Registry.register(
				BuiltInClientRegistries.MENU_SCREEN,
				ResourceKey.create(ClientRegistries.MENU_SCREEN, key),
				MenuScreens.ScreenConstructor<M, U> { menu, inventory, title ->
					factory.create(menu, inventory, title)
				},
			)
		}
	}

	private val registerMenuScreensEvent = StickyEvent {
		RegisterMenuScreensEventContext(registrar)
	}

	val registerMenuScreens: Event<RegisterMenuScreensEventContext>
		get() = registerMenuScreensEvent

	internal fun initialize() {
		registerMenuScreensEvent.dispatchOnce(RegisterMenuScreensEventContext(registrar))
	}
}
