package dev.pandasystems.pandalib.core.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.tree.LiteralCommandNode
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.Subscription
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.commands.CommandBuildContext
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands

val Commands.CommandSelection.includesIntegrated: Boolean
    get() = this == Commands.CommandSelection.ALL || this == Commands.CommandSelection.INTEGRATED

val Commands.CommandSelection.includesDedicated: Boolean
    get() = this == Commands.CommandSelection.ALL || this == Commands.CommandSelection.DEDICATED

fun Commands.CommandSelection.matches(environment: Commands.CommandSelection): Boolean = when (this) {
    Commands.CommandSelection.ALL -> true
    Commands.CommandSelection.DEDICATED -> environment.includesDedicated
    Commands.CommandSelection.INTEGRATED -> environment.includesIntegrated
}

inline fun <reified T> CommandContext<*>.getArgument(name: String): T =
    getArgument(name, T::class.java)

data class CommandRegistrationContext(
    val dispatcher: CommandDispatcher<CommandSourceStack>,
    val buildContext: CommandBuildContext,
    val selection: Commands.CommandSelection,
) {
    fun register(command: LiteralArgumentBuilder<CommandSourceStack>): LiteralCommandNode<CommandSourceStack> =
        dispatcher.register(command)

    fun literal(name: String): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal(name)

    fun <T : Any> argument(name: String, type: ArgumentType<T>): RequiredArgumentBuilder<CommandSourceStack, T> =
        Commands.argument(name, type)
}

fun interface CommandRegistrationListener {
    fun register(context: CommandRegistrationContext)
}

object CommandRegistry {
    @JvmStatic
    val registration: Event<CommandRegistrationContext>
        get() = CorePlatforms.common.commandRegistration

    @JvmStatic
    @JvmOverloads
    fun register(
        selection: Commands.CommandSelection = Commands.CommandSelection.ALL,
        listener: CommandRegistrationListener,
    ): Subscription = registration.subscribe { context ->
        if (selection.matches(context.selection)) {
            listener.register(context)
        }
    }

    @JvmSynthetic
    fun register(
        selection: Commands.CommandSelection = Commands.CommandSelection.ALL,
        listener: CommandRegistrationContext.() -> Unit,
    ): Subscription = register(selection, CommandRegistrationListener(listener))
}
