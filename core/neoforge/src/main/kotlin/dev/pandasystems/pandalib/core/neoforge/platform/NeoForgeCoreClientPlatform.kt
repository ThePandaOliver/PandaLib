package dev.pandasystems.pandalib.core.neoforge.platform

import com.google.auto.service.AutoService
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext
import dev.pandasystems.pandalib.core.command.ClientCommandSource
import dev.pandasystems.pandalib.core.command.adaptClientCommandTree
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterKeyMappingsEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterMenuScreensEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCharTypedEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCloseEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenInitEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenKeyEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseButtonEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseScrollEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenRenderEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientLevelEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientPlayerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientReloadListenerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientTickEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.HudLayerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ItemTooltipEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.KeyMappingEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.MenuScreenEventsImpl
import dev.pandasystems.pandalib.core.mod.ModConfigScreenPlatform
import dev.pandasystems.pandalib.core.neoforge.event.client.ScreenEventsImpl
import dev.pandasystems.pandalib.core.neoforge.mod.NeoForgeModConfigScreenPlatform
import dev.pandasystems.pandalib.core.platform.ClientEventPlatform
import dev.pandasystems.pandalib.core.platform.CoreClientPlatform
import net.minecraft.client.Minecraft
import net.minecraft.client.core.registries.ClientRegistries
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.commands.CommandSourceStack
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.registries.RegisterEvent
import java.util.function.Supplier

@AutoService(CoreClientPlatform::class)
class NeoForgeCoreClientPlatform : CoreClientPlatform {
	override val modConfigScreens: ModConfigScreenPlatform = NeoForgeModConfigScreenPlatform()

	override val clientCommandRegistration: Event<ClientCommandRegistrationContext> =
		event<ClientCommandRegistrationContext>().also { event ->
			NeoForge.EVENT_BUS.addListener<RegisterClientCommandsEvent> { registerEvent ->
				val commonDispatcher = CommandDispatcher<ClientCommandSource>()
				event.invoke(ClientCommandRegistrationContext(commonDispatcher, registerEvent.buildContext))
				adaptClientCommandTree(
					sourceRoot = commonDispatcher.root,
					targetRoot = registerEvent.dispatcher.root,
					wrapSource = { NeoForgeClientCommandSourceAdapter(it) },
					unwrapSource = { source ->
						(source as? NeoForgeClientCommandSourceAdapter)?.delegate
							?: error("Unsupported ClientCommandSource instance: ${source::class.java.name}")
					}
				)
			}
		}

	override val events: ClientEventPlatform = object : ClientEventPlatform {
		override val clientSetup: Event<ModSetupEventContext>
			get() = ClientModLifecycleEventsImpl.clientSetup

		override val registerClientReloadListeners: Event<RegisterClientReloadListenersEventContext>
			get() = ClientReloadListenerEventsImpl.registerClientListeners
		override val registerHudLayers: Event<RegisterHudLayersEventContext>
			get() = HudLayerEventsImpl.registerLayers
		override val registerKeyMappings: Event<RegisterKeyMappingsEventContext>
			get() = KeyMappingEventsImpl.registerKeyMappings
		override val registerMenuScreens: Event<RegisterMenuScreensEventContext>
			get() = MenuScreenEventsImpl.registerMenuScreens

		override val itemTooltip: Event<ItemTooltipEventContext>
			get() = ItemTooltipEventsImpl.tooltip

		override val screenBeforeInit: Event<ScreenInitEventContext>
			get() = ScreenEventsImpl.beforeInit
		override val screenAfterInit: Event<ScreenInitEventContext>
			get() = ScreenEventsImpl.afterInit
		override val screenBeforeRender: Event<ScreenRenderEventContext>
			get() = ScreenEventsImpl.beforeRender
		override val screenAfterRender: Event<ScreenRenderEventContext>
			get() = ScreenEventsImpl.afterRender
		override val screenClose: Event<ScreenCloseEventContext>
			get() = ScreenEventsImpl.close
		override val screenKeyPressed: Event<ScreenKeyEventContext>
			get() = ScreenEventsImpl.keyPressed
		override val screenKeyReleased: Event<ScreenKeyEventContext>
			get() = ScreenEventsImpl.keyReleased
		override val screenCharTyped: Event<ScreenCharTypedEventContext>
			get() = ScreenEventsImpl.charTyped
		override val screenMouseClicked: Event<ScreenMouseButtonEventContext>
			get() = ScreenEventsImpl.mouseClicked
		override val screenMouseReleased: Event<ScreenMouseButtonEventContext>
			get() = ScreenEventsImpl.mouseReleased
		override val screenMouseScrolled: Event<ScreenMouseScrollEventContext>
			get() = ScreenEventsImpl.mouseScrolled

		override val clientStarted: Event<ClientLifecycleEventContext>
			get() = ClientLifecycleEventsImpl.started
		override val clientStopping: Event<ClientLifecycleEventContext>
			get() = ClientLifecycleEventsImpl.stopping

		override val clientTickPre: Event<ClientTickEventContext>
			get() = ClientTickEventsImpl.preClientTick
		override val clientTickPost: Event<ClientTickEventContext>
			get() = ClientTickEventsImpl.postClientTick
		override val clientLevelTickPre: Event<ClientLevelTickEventContext>
			get() = ClientTickEventsImpl.preClientLevelTick
		override val clientLevelTickPost: Event<ClientLevelTickEventContext>
			get() = ClientTickEventsImpl.postClientLevelTick

		override val clientLevelLoad: Event<ClientLevelEventContext>
			get() = ClientLevelEventsImpl.levelLoad

		override val clientPlayerJoin: Event<ClientPlayerJoinEventContext>
			get() = ClientPlayerEventsImpl.playerJoin
		override val clientPlayerLeave: Event<ClientPlayerLeaveEventContext>
			get() = ClientPlayerEventsImpl.playerLeave
	}

	override fun <T : Entity> registerEntityRenderer(
		type: Supplier<out EntityType<out T>>,
		provider: EntityRendererProvider<T>,
	) {
		enqueueEntity { helper ->
			val entityType = type.get()
			val key = BuiltInRegistries.ENTITY_TYPE.getKey(entityType)
			helper.register(key, provider)
		}
	}

	override fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
		type: Supplier<out BlockEntityType<out T>>,
		provider: BlockEntityRendererProvider<T, S>,
	) {
		enqueueBlockEntity { helper ->
			val blockEntityType = type.get()
			val key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntityType)
				?: error("Unregistered block entity type: $blockEntityType")
			helper.register(key, provider)
		}
	}

	private class NeoForgeClientCommandSourceAdapter(
		val delegate: CommandSourceStack,
	) : ClientCommandSource {
		override val client: Minecraft get() = Minecraft.getInstance()
		override val player: LocalPlayer
			get() = (delegate.entity as? LocalPlayer)
				?: Minecraft.getInstance().player
				?: error("Client player is not available")
		override val level: ClientLevel
			get() = (delegate.unsidedLevel as? ClientLevel)
				?: Minecraft.getInstance().level
				?: error("Client level is not available")
		override val entity: Entity get() = delegate.entity ?: player
		override val position: Vec3 get() = delegate.position
		override val rotation: Vec2 get() = delegate.rotation
		override val isAttended: Boolean get() = true

		override fun sendFeedback(message: Component) {
			delegate.sendSuccess({ message }, false)
		}

		override fun sendError(message: Component) {
			delegate.sendFailure(message)
		}
	}

	companion object {
		private val queuedEntityRenderers = mutableListOf<(RegisterEvent.RegisterHelper<EntityRendererProvider<*>>) -> Unit>()
		private val queuedBlockEntityRenderers = mutableListOf<(RegisterEvent.RegisterHelper<BlockEntityRendererProvider<*, *>>) -> Unit>()

		private fun enqueueEntity(action: (RegisterEvent.RegisterHelper<EntityRendererProvider<*>>) -> Unit) {
			synchronized(queuedEntityRenderers) {
				queuedEntityRenderers.add(action)
			}
		}

		private fun enqueueBlockEntity(action: (RegisterEvent.RegisterHelper<BlockEntityRendererProvider<*, *>>) -> Unit) {
			synchronized(queuedBlockEntityRenderers) {
				queuedBlockEntityRenderers.add(action)
			}
		}

		internal fun onRegisterRenderers(event: RegisterEvent) {
			event.register(ClientRegistries.ENTITY_RENDERER) { helper ->
				synchronized(queuedEntityRenderers) {
					queuedEntityRenderers.forEach { it(helper) }
					queuedEntityRenderers.clear()
				}
			}
			event.register(ClientRegistries.BLOCK_ENTITY_RENDERER) { helper ->
				synchronized(queuedBlockEntityRenderers) {
					queuedBlockEntityRenderers.forEach { it(helper) }
					queuedBlockEntityRenderers.clear()
				}
			}
		}
	}
}
