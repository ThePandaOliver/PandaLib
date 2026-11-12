package dev.pandasystems.pandalib.core.command

import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder

object ClientCommands {
	fun literal(name: String): LiteralArgumentBuilder<ClientCommandSource> =
		LiteralArgumentBuilder.literal(name)

	fun <T : Any> argument(name: String, type: ArgumentType<T>): RequiredArgumentBuilder<ClientCommandSource, T> =
		RequiredArgumentBuilder.argument(name, type)
}
