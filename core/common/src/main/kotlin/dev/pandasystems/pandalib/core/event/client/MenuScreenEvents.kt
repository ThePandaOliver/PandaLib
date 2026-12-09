package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.MenuType

fun interface MenuScreenFactory<M : AbstractContainerMenu, U> where U : Screen, U : MenuAccess<M> {
	fun create(menu: M, inventory: Inventory, title: Component): U
}

interface MenuScreenRegistrar {
	fun <M : AbstractContainerMenu, U> register(
		menuType: MenuType<out M>,
		factory: MenuScreenFactory<M, U>,
	) where U : Screen, U : MenuAccess<M>
}

class RegisterMenuScreensEventContext(
	private val registrar: MenuScreenRegistrar,
) {
	fun <M : AbstractContainerMenu, U> register(
		menuType: MenuType<out M>,
		factory: MenuScreenFactory<M, U>,
	) where U : Screen, U : MenuAccess<M> {
		registrar.register(menuType, factory)
	}
}

object MenuScreenEvents {
	@JvmStatic
	val registerMenuScreens: Event<RegisterMenuScreensEventContext>
		get() = CorePlatforms.client.events.registerMenuScreens
}
