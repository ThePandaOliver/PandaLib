package dev.pandasystems.pandalib.testmod

import com.mojang.brigadier.arguments.StringArgumentType
import dev.pandasystems.pandalib.core.command.CommandRegistry
import dev.pandasystems.pandalib.core.command.getArgument
import dev.pandasystems.pandalib.core.handles.id
import dev.pandasystems.pandalib.core.registry.DeferredRegistry
import dev.pandasystems.pandalib.testmod.networking.NetworkTestManager
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Item

object CommonTestMod {
	val items = DeferredRegistry.create(Registries.ITEM)
	val testItem = items.register(id("pandalib_test", "test_item")) { key ->
		Item(Item.Properties().setId(key))
	}

	fun init() {
		items.finalizeRegistration()
		NetworkTestManager.registerHandlers()

		CommandRegistry.register {
			register(
				literal("pandatest")
					.then(
						literal("ping").executes { ctx ->
							ctx.source.sendSuccess({ Component.literal("PandaLib test pong!") }, false)
							1
						}
					)
					.then(
						literal("echo").then(
							argument("message", StringArgumentType.greedyString()).executes { ctx ->
								val message = ctx.getArgument<String>("message")
								ctx.source.sendSuccess({ Component.literal(message) }, false)
								1
							}
						)
					)
			)
		}
	}
}
