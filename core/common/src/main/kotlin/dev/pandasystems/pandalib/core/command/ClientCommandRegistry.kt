package dev.pandasystems.pandalib.core.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.tree.LiteralCommandNode
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.Subscription
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.commands.CommandBuildContext

data class ClientCommandRegistrationContext(
    val dispatcher: CommandDispatcher<ClientCommandSource>,
    val buildContext: CommandBuildContext,
) {
    fun register(command: LiteralArgumentBuilder<ClientCommandSource>): LiteralCommandNode<ClientCommandSource> =
        dispatcher.register(command)

    fun literal(name: String): LiteralArgumentBuilder<ClientCommandSource> =
        ClientCommands.literal(name)

    fun <T : Any> argument(name: String, type: ArgumentType<T>): RequiredArgumentBuilder<ClientCommandSource, T> =
        ClientCommands.argument(name, type)
}

fun interface ClientCommandRegistrationListener {
    fun register(context: ClientCommandRegistrationContext)
}

object ClientCommandRegistry {
    @JvmStatic
    val registration: Event<ClientCommandRegistrationContext>
        get() = CorePlatforms.client.clientCommandRegistration

    @JvmStatic
    fun register(listener: ClientCommandRegistrationListener): Subscription =
        registration.subscribe { listener.register(it) }

    @JvmSynthetic
    fun register(listener: ClientCommandRegistrationContext.() -> Unit): Subscription =
        register(ClientCommandRegistrationListener(listener))
}
