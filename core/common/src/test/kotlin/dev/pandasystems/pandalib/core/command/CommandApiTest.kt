package dev.pandasystems.pandalib.core.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.exceptions.CommandSyntaxException
import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext
import dev.pandasystems.pandalib.core.command.ClientCommandSource
import dev.pandasystems.pandalib.core.command.ClientCommands
import dev.pandasystems.pandalib.core.command.adaptClientCommandTree
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.commands.CommandBuildContext
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.core.Registry
import net.minecraft.core.RegistryAccess
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.permissions.PermissionSet
import net.minecraft.world.entity.Entity
import net.minecraft.world.flag.FeatureFlagSet
import net.minecraft.world.flag.FeatureFlags
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import java.lang.reflect.Proxy
import java.util.concurrent.CompletableFuture
import java.util.stream.Stream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CommandApiTest {
	private class FakeTargetSource(
		val attended: Boolean = true
	) {
		val feedback = mutableListOf<String>()
		val errors = mutableListOf<String>()
	}

	private class FakeClientCommandSource(
		val target: FakeTargetSource
	) : ClientCommandSource {
		override val client: Minecraft
			get() = error("Minecraft client not available in unit test")
		override val player: LocalPlayer
			get() = error("LocalPlayer not available in unit test")
		override val level: ClientLevel
			get() = error("ClientLevel not available in unit test")
		override val entity: Entity
			get() = error("Entity not available in unit test")
		override val position: Vec3 = Vec3.ZERO
		override val rotation: Vec2 = Vec2.ZERO
		override val isAttended: Boolean get() = target.attended

		override fun sendFeedback(message: Component) {
			target.feedback += message.string
		}

		override fun sendError(message: Component) {
			target.errors += message.string
		}

		override fun getOnlinePlayerNames(): Collection<String> = listOf("Alice", "Bob")
		override fun getAllTeams(): Collection<String> = emptyList()
		override fun getAvailableSounds(): Stream<Identifier> = Stream.empty()
		override fun getAvailablePostEffects(): Stream<Identifier> = Stream.empty()
		override fun customSuggestion(context: com.mojang.brigadier.context.CommandContext<*>): CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> =
			com.mojang.brigadier.suggestion.Suggestions.empty()

		override fun levels(): Set<ResourceKey<Level>> = emptySet()
		override fun registryAccess(): RegistryAccess = RegistryAccess.EMPTY
		override fun enabledFeatures(): FeatureFlagSet = FeatureFlags.DEFAULT_FLAGS
		override fun <E : Any> suggestRegistryElements(
			key: ResourceKey<out Registry<E>>,
			elements: SharedSuggestionProvider.ElementSuggestionType,
			builder: com.mojang.brigadier.suggestion.SuggestionsBuilder,
			context: com.mojang.brigadier.context.CommandContext<*>,
			filter: java.util.function.Predicate<E>
		): CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> =
			com.mojang.brigadier.suggestion.Suggestions.empty()

		override fun permissions(): PermissionSet = PermissionSet.NO_PERMISSIONS
	}

	@Test
	fun `adaptClientCommandTree executes literals, arguments, and feedback`() {
		val commonDispatcher = CommandDispatcher<ClientCommandSource>()
		commonDispatcher.register(
			ClientCommands.literal("greet")
				.then(
					ClientCommands.argument("name", StringArgumentType.word())
						.then(
							ClientCommands.argument("count", IntegerArgumentType.integer(1))
								.executes { ctx ->
									val name = ctx.getArgument<String>("name")
									val count = ctx.getArgument<Int>("count")
									ctx.source.sendFeedback(Component.literal("Hello $name x$count"))
									count
								}
						)
				)
		)

		val targetDispatcher = CommandDispatcher<FakeTargetSource>()
		adaptClientCommandTree(
			sourceRoot = commonDispatcher.root,
			targetRoot = targetDispatcher.root,
			wrapSource = { FakeClientCommandSource(it) },
			unwrapSource = { (it as FakeClientCommandSource).target }
		)

		val target = FakeTargetSource()
		val result = targetDispatcher.execute("greet Panda 3", target)

		assertEquals(3, result)
		assertEquals(listOf("Hello Panda x3"), target.feedback)
		assertTrue(target.errors.isEmpty())
	}

	@Test
	fun `adaptClientCommandTree respects requirements and custom suggestions`() {
		val commonDispatcher = CommandDispatcher<ClientCommandSource>()
		commonDispatcher.register(
			ClientCommands.literal("restricted")
				.requires { it.isAttended }
				.then(
					ClientCommands.argument("mode", StringArgumentType.word())
						.suggests { ctx, builder ->
							SharedSuggestionProvider.suggest(ctx.source.onlinePlayerNames, builder)
						}
						.executes { ctx ->
							ctx.source.sendError(Component.literal("Chosen: ${ctx.getArgument<String>("mode")}"))
							1
						}
				)
		)

		val targetDispatcher = CommandDispatcher<FakeTargetSource>()
		adaptClientCommandTree(
			sourceRoot = commonDispatcher.root,
			targetRoot = targetDispatcher.root,
			wrapSource = { FakeClientCommandSource(it) },
			unwrapSource = { (it as FakeClientCommandSource).target }
		)

		val unattended = FakeTargetSource(attended = false)
		assertFailsWith<CommandSyntaxException> {
			targetDispatcher.execute("restricted Alice", unattended)
		}

		val attended = FakeTargetSource(attended = true)
		val parse = targetDispatcher.parse("restricted ", attended)
		val suggestions = targetDispatcher.getCompletionSuggestions(parse).get()
		assertEquals(listOf("Alice", "Bob"), suggestions.list.map { it.text })

		val result = targetDispatcher.execute("restricted Bob", attended)
		assertEquals(1, result)
		assertEquals(listOf("Chosen: Bob"), attended.errors)
	}

	@Test
	fun `adaptClientCommandTree preserves redirects`() {
		val commonDispatcher = CommandDispatcher<ClientCommandSource>()
		val main = commonDispatcher.register(
			ClientCommands.literal("main")
				.then(
					ClientCommands.literal("ping").executes { ctx ->
						ctx.source.sendFeedback(Component.literal("pong"))
						1
					}
				)
		)
		commonDispatcher.register(
			ClientCommands.literal("alias").redirect(main)
		)

		val targetDispatcher = CommandDispatcher<FakeTargetSource>()
		adaptClientCommandTree(
			sourceRoot = commonDispatcher.root,
			targetRoot = targetDispatcher.root,
			wrapSource = { FakeClientCommandSource(it) },
			unwrapSource = { (it as FakeClientCommandSource).target }
		)

		val target = FakeTargetSource()
		val result = targetDispatcher.execute("alias ping", target)
		assertEquals(1, result)
		assertEquals(listOf("pong"), target.feedback)
	}

	@Test
	fun `command selection helpers and registration contexts behave correctly`() {
		assertTrue(Commands.CommandSelection.ALL.includesIntegrated)
		assertTrue(Commands.CommandSelection.ALL.includesDedicated)
		assertTrue(Commands.CommandSelection.INTEGRATED.includesIntegrated)
		assertFalse(Commands.CommandSelection.INTEGRATED.includesDedicated)
		assertFalse(Commands.CommandSelection.DEDICATED.includesIntegrated)
		assertTrue(Commands.CommandSelection.DEDICATED.includesDedicated)

		assertTrue(Commands.CommandSelection.ALL.matches(Commands.CommandSelection.INTEGRATED))
		assertTrue(Commands.CommandSelection.ALL.matches(Commands.CommandSelection.DEDICATED))
		assertTrue(Commands.CommandSelection.ALL.matches(Commands.CommandSelection.ALL))
		assertTrue(Commands.CommandSelection.INTEGRATED.matches(Commands.CommandSelection.INTEGRATED))
		assertTrue(Commands.CommandSelection.INTEGRATED.matches(Commands.CommandSelection.ALL))
		assertFalse(Commands.CommandSelection.INTEGRATED.matches(Commands.CommandSelection.DEDICATED))
		assertTrue(Commands.CommandSelection.DEDICATED.matches(Commands.CommandSelection.DEDICATED))
		assertTrue(Commands.CommandSelection.DEDICATED.matches(Commands.CommandSelection.ALL))
		assertFalse(Commands.CommandSelection.DEDICATED.matches(Commands.CommandSelection.INTEGRATED))

		val dummyBuildContext = Proxy.newProxyInstance(
			CommandBuildContext::class.java.classLoader,
			arrayOf(CommandBuildContext::class.java)
		) { _, _, _ -> error("Unused in test") } as CommandBuildContext

		val serverDispatcher = CommandDispatcher<CommandSourceStack>()
		val serverContext = CommandRegistrationContext(
			dispatcher = serverDispatcher,
			buildContext = dummyBuildContext,
			selection = Commands.CommandSelection.ALL
		)
		serverContext.register(
			LiteralArgumentBuilder.literal<CommandSourceStack>("echo").then(
				RequiredArgumentBuilder.argument<CommandSourceStack, String>("text", StringArgumentType.word()).executes { ctx ->
					ctx.getArgument<String>("text").length
				}
			)
		)
		assertNotNull(serverDispatcher.root.getChild("echo"))
		assertNotNull(serverDispatcher.root.getChild("echo").getChild("text"))

		val clientDispatcher = CommandDispatcher<ClientCommandSource>()
		val clientContext = ClientCommandRegistrationContext(
			dispatcher = clientDispatcher,
			buildContext = dummyBuildContext
		)
		clientContext.register(
			clientContext.literal("echo").then(
				clientContext.argument("text", StringArgumentType.word()).executes { ctx ->
					val text = ctx.getArgument<String>("text")
					ctx.source.sendFeedback(Component.literal(text))
					text.length
				}
			)
		)
		val target = FakeTargetSource()
		assertEquals(5, clientDispatcher.execute("echo hello", FakeClientCommandSource(target)))
		assertEquals(listOf("hello"), target.feedback)
	}
}
