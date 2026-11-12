package dev.pandasystems.pandalib.core.command

import com.mojang.brigadier.Command
import com.mojang.brigadier.RedirectModifier
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.context.ParsedCommandNode
import com.mojang.brigadier.tree.ArgumentCommandNode
import com.mojang.brigadier.tree.CommandNode
import com.mojang.brigadier.tree.LiteralCommandNode
import com.mojang.brigadier.tree.RootCommandNode
import java.util.IdentityHashMap
import java.util.function.Predicate

fun <Target : Any> adaptClientCommandTree(
	sourceRoot: RootCommandNode<ClientCommandSource>,
	targetRoot: RootCommandNode<Target>,
	wrapSource: (Target) -> ClientCommandSource,
	unwrapSource: (ClientCommandSource) -> Target
) {
	val nodeMap = IdentityHashMap<CommandNode<ClientCommandSource>, CommandNode<Target>>()
	val reverseMap = IdentityHashMap<CommandNode<Target>, CommandNode<ClientCommandSource>>()
	nodeMap[sourceRoot] = targetRoot
	reverseMap[targetRoot] = sourceRoot

	fun adaptContext(ctx: CommandContext<Target>): CommandContext<ClientCommandSource> {
		val mappedNodes = ctx.nodes.mapNotNull { parsed ->
			reverseMap[parsed.node]?.let { commonNode ->
				ParsedCommandNode(commonNode, parsed.range)
			}
		}
		return AdaptedCommandContext(
			delegate = ctx,
			source = wrapSource(ctx.source),
			rootNode = sourceRoot,
			nodes = mappedNodes,
			child = ctx.child?.let(::adaptContext)
		)
	}

	fun convertNode(node: CommandNode<ClientCommandSource>): CommandNode<Target> {
		nodeMap[node]?.let { return it }

		val targetRedirect = node.redirect?.let { redirectTarget ->
			check(redirectTarget !== node) { "Self-redirecting command node '${node.name}' is not supported" }
			convertNode(redirectTarget)
		}

		val targetModifier: RedirectModifier<Target>? = node.redirectModifier?.let { modifier ->
			RedirectModifier { ctx ->
				modifier.apply(adaptContext(ctx)).map(unwrapSource)
			}
		}

		val targetRequirement = Predicate<Target> { targetSource ->
			node.canUse(wrapSource(targetSource))
		}

		val targetCommand: Command<Target>? = node.command?.let { command ->
			Command { ctx ->
				command.run(adaptContext(ctx))
			}
		}

		val builder: ArgumentBuilder<Target, *> = when (node) {
			is LiteralCommandNode<ClientCommandSource> -> {
				LiteralArgumentBuilder.literal<Target>(node.literal)
			}

			is ArgumentCommandNode<ClientCommandSource, *> -> {
				@Suppress("UNCHECKED_CAST")
				val argNode = node as ArgumentCommandNode<ClientCommandSource, Any?>
				RequiredArgumentBuilder.argument<Target, Any?>(argNode.name, argNode.type).apply {
					argNode.customSuggestions?.let { provider ->
						suggests { ctx, suggestionsBuilder ->
							provider.getSuggestions(adaptContext(ctx), suggestionsBuilder)
						}
					}
				}
			}

			else -> error("Unsupported Brigadier CommandNode type: ${node::class.java.name}")
		}

		builder.requires(targetRequirement)
		if (targetCommand != null) {
			builder.executes(targetCommand)
		}
		if (targetRedirect != null || targetModifier != null || node.isFork) {
			builder.forward(targetRedirect, targetModifier, node.isFork)
		}

		val built = builder.build()
		nodeMap[node] = built
		reverseMap[built] = node

		for (child in node.children) {
			built.addChild(convertNode(child))
		}

		return built
	}

	for (child in sourceRoot.children) {
		targetRoot.addChild(convertNode(child))
	}
}

private class AdaptedCommandContext<Target>(
	private val delegate: CommandContext<Target>,
	source: ClientCommandSource,
	rootNode: CommandNode<ClientCommandSource>,
	nodes: List<ParsedCommandNode<ClientCommandSource>>,
	child: CommandContext<ClientCommandSource>?
) : CommandContext<ClientCommandSource>(
	source,
	delegate.input,
	emptyMap(),
	null,
	rootNode,
	nodes,
	delegate.range,
	child,
	null,
	delegate.isForked
) {
	override fun <V> getArgument(name: String, clazz: Class<V>): V =
		delegate.getArgument(name, clazz)

	override fun copyFor(source: ClientCommandSource): CommandContext<ClientCommandSource> {
		if (this.source === source) return this
		return AdaptedCommandContext(delegate, source, rootNode, nodes, child)
	}
}
