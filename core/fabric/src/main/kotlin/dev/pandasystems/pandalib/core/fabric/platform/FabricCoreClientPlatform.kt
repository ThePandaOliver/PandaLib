package dev.pandasystems.pandalib.core.fabric.platform

import com.google.auto.service.AutoService
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext
import dev.pandasystems.pandalib.core.command.ClientCommandSource
import dev.pandasystems.pandalib.core.command.adaptClientCommandTree
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.platform.CoreClientPlatform
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.EntityRenderers
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.core.HolderLookup
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import java.util.function.Supplier

@AutoService(CoreClientPlatform::class)
class FabricCoreClientPlatform : CoreClientPlatform {
	override val clientCommandRegistration: Event<ClientCommandRegistrationContext> =
		event<ClientCommandRegistrationContext>().also { event ->
			ClientCommandRegistrationCallback.EVENT.register { dispatcher, buildContext ->
				val commonDispatcher = CommandDispatcher<ClientCommandSource>()
				event.invoke(ClientCommandRegistrationContext(commonDispatcher, buildContext))
				adaptClientCommandTree(
					sourceRoot = commonDispatcher.root,
					targetRoot = dispatcher.root,
					wrapSource = { FabricClientCommandSourceAdapter(it) },
					unwrapSource = { source ->
						(source as? FabricClientCommandSourceAdapter)?.delegate
							?: error("Unsupported ClientCommandSource instance: ${source::class.java.name}")
					}
				)
			}
		}

	override fun <T : Entity> registerEntityRenderer(
		type: Supplier<out EntityType<out T>>,
		provider: EntityRendererProvider<T>,
	) {
		EntityRenderers.register(type.get(), provider)
	}

	override fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
		type: Supplier<out BlockEntityType<out T>>,
		provider: BlockEntityRendererProvider<T, S>,
	) {
		BlockEntityRenderers.register(type.get(), provider)
	}

	private class FabricClientCommandSourceAdapter(
		val delegate: FabricClientCommandSource,
	) : ClientCommandSource, SharedSuggestionProvider by delegate {
		override val client: Minecraft get() = delegate.client
		override val player: LocalPlayer get() = delegate.player
		override val level: ClientLevel get() = delegate.level
		override val entity: Entity get() = delegate.entity
		override val position: Vec3 get() = delegate.position
		override val rotation: Vec2 get() = delegate.rotation
		override val isAttended: Boolean get() = delegate.attended()

		override fun sendFeedback(message: Component) = delegate.sendFeedback(message)
		override fun sendError(message: Component) = delegate.sendError(message)

		override fun getCustomTabSuggestions(): Collection<String> = delegate.customTabSuggestions
		override fun getSelectedEntities(): Collection<String> = delegate.selectedEntities
		override fun getRelevantCoordinates(): Collection<SharedSuggestionProvider.TextCoordinates> =
			delegate.relevantCoordinates

		override fun getAbsoluteCoordinates(): Collection<SharedSuggestionProvider.TextCoordinates> =
			delegate.absoluteCoordinates

		override fun suggestRegistryElements(
			registry: HolderLookup<*>,
			elements: SharedSuggestionProvider.ElementSuggestionType,
			builder: SuggestionsBuilder,
		) {
			delegate.suggestRegistryElements(registry, elements, builder)
		}
	}
}
