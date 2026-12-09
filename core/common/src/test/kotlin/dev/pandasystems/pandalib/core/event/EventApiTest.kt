package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLevelEvents
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEvents
import dev.pandasystems.pandalib.core.event.client.ClientModLifecycleEvents
import dev.pandasystems.pandalib.core.event.client.ClientPlayerEvents
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext
import dev.pandasystems.pandalib.core.event.client.ClientReloadListenerEvents
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientTickEvents
import dev.pandasystems.pandalib.core.event.client.HudLayer
import dev.pandasystems.pandalib.core.event.client.HudLayerEvents
import dev.pandasystems.pandalib.core.event.client.HudLayerRegistrar
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEvents
import dev.pandasystems.pandalib.core.event.client.KeyMappingEvents
import dev.pandasystems.pandalib.core.event.client.MenuScreenEvents
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterKeyMappingsEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterMenuScreensEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCharTypedEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCloseEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenEvents
import dev.pandasystems.pandalib.core.event.client.ScreenInitEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenKeyEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseButtonEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseScrollEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenRenderEventContext
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.handles.id
import dev.pandasystems.pandalib.core.mod.ModConfigScreenPlatform
import dev.pandasystems.pandalib.core.mod.ModInfo
import dev.pandasystems.pandalib.core.mod.ModPlatform
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreenFactory
import dev.pandasystems.pandalib.core.platform.ClientEventPlatform
import dev.pandasystems.pandalib.core.platform.CommonEventPlatform
import dev.pandasystems.pandalib.core.platform.CoreClientPlatform
import dev.pandasystems.pandalib.core.platform.CorePlatform
import dev.pandasystems.pandalib.core.platform.RuntimeEnvironment
import dev.pandasystems.pandalib.core.platform.RuntimeType
import dev.pandasystems.pandalib.core.platform.Services
import dev.pandasystems.pandalib.core.registry.DeferredRegistry
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.core.Registry
import net.minecraft.core.RegistryAccess
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import java.nio.file.Path
import java.util.function.Supplier
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EventApiTest {
	@AfterTest
	fun cleanupOverrides() {
		Services.clearOverride(CorePlatform::class.java)
		Services.clearOverride(CoreClientPlatform::class.java)
	}

	@Test
	fun `event dispatches listeners by priority and preserves FIFO within each priority`() {
		val evt = event<String>()
		val log = mutableListOf<String>()

		evt.subscribe(EventPriority.LOWEST) { log += "lowest-1:$it" }
		evt.subscribe(EventPriority.NORMAL) { log += "normal-1:$it" }
		evt.subscribe(EventPriority.HIGHEST) { log += "highest-1:$it" }
		evt.subscribe(EventPriority.LOW) { log += "low-1:$it" }
		evt.subscribe(EventPriority.HIGH) { log += "high-1:$it" }
		evt.subscribe { log += "normal-2:$it" }
		evt.subscribe(EventPriority.HIGHEST) { log += "highest-2:$it" }

		val result = evt("go")

		assertEquals("go", result)
		assertEquals(
			listOf(
				"highest-1:go",
				"highest-2:go",
				"high-1:go",
				"normal-1:go",
				"normal-2:go",
				"low-1:go",
				"lowest-1:go",
			),
			log,
		)
	}

	@Test
	fun `event unsubscribe is idempotent and removes only the unsubscribed listener`() {
		val evt = event<Unit>()
		val calls = mutableListOf<String>()

		val subA = evt.subscribe { calls += "A" }
		evt.subscribe { calls += "B" }

		evt(Unit)
		subA.unsubscribe()
		subA.unsubscribe()
		evt(Unit)

		assertEquals(listOf("A", "B", "B"), calls)
	}

	@Test
	fun `cancellable defaults to not canceled and cancel sets isCanceled`() {
		data class TestCancellable(override var isCanceled: Boolean = false) : Cancellable

		val evt = event<TestCancellable>()
		evt.subscribe(EventPriority.HIGH) { it.cancel() }
		evt.subscribe(EventPriority.LOW) {
			assertTrue(it.isCanceled)
		}

		val ctx = TestCancellable()
		assertFalse(ctx.isCanceled)
		evt(ctx)
		assertTrue(ctx.isCanceled)
	}

	@Test
	fun `sticky event dispatches once in priority order and replays late subscribers immediately`() {
		val log = mutableListOf<String>()
		var lateFactoryCalls = 0
		val sticky = StickyEvent {
			lateFactoryCalls++
			"late-$lateFactoryCalls"
		}

		val removedBeforeDispatch = sticky.subscribe(EventPriority.HIGHEST) { log += "removed:$it" }
		sticky.subscribe(EventPriority.LOW) { log += "low:$it" }
		sticky.subscribe(EventPriority.HIGH) { log += "high:$it" }
		sticky.subscribe { log += "normal:$it" }

		removedBeforeDispatch.unsubscribe()
		assertFalse(sticky.isDispatched)

		assertTrue(sticky.dispatchOnce("initial"))
		assertTrue(sticky.isDispatched)
		assertFalse(sticky.dispatchOnce("duplicate"))

		assertEquals(listOf("high:initial", "normal:initial", "low:initial"), log)
		assertEquals(0, lateFactoryCalls)

		val lateSub = sticky.subscribe(EventPriority.HIGHEST) { log += "late-sub:$it" }
		lateSub.unsubscribe()

		assertEquals(1, lateFactoryCalls)
		assertEquals(
			listOf("high:initial", "normal:initial", "low:initial", "late-sub:late-1"),
			log,
		)
	}

	@Test
	fun `mod setup context delegates enqueueWork`() {
		val queued = mutableListOf<Runnable>()
		val ctx = ModSetupEventContext(workEnqueuer = { queued += it })
		var ran = false

		ctx.enqueueWork { ran = true }
		assertFalse(ran)
		assertEquals(1, queued.size)

		queued.single().run()
		assertTrue(ran)
	}

	@Test
	fun `mod setup context default workEnqueuer runs immediately`() {
		val ctx = ModSetupEventContext()
		var ran = false
		ctx.enqueueWork { ran = true }
		assertTrue(ran)
	}

	@Test
	fun `interaction event context synchronizes result and cancellation state`() {
		class TestInteractionContext(
			override var result: net.minecraft.world.InteractionResult = net.minecraft.world.InteractionResult.PASS,
		) : InteractionEventContext

		val ctx = TestInteractionContext()
		assertFalse(ctx.isCanceled)
		assertEquals(net.minecraft.world.InteractionResult.PASS, ctx.result)

		ctx.cancel()
		assertTrue(ctx.isCanceled)
		assertEquals(net.minecraft.world.InteractionResult.FAIL, ctx.result)

		ctx.cancel(net.minecraft.world.InteractionResult.SUCCESS)
		assertTrue(ctx.isCanceled)
		assertEquals(net.minecraft.world.InteractionResult.SUCCESS, ctx.result)

		// Setting isCanceled = true preserves existing non-PASS result
		ctx.isCanceled = true
		assertEquals(net.minecraft.world.InteractionResult.SUCCESS, ctx.result)

		// Uncanceling resets result back to PASS
		ctx.isCanceled = false
		assertFalse(ctx.isCanceled)
		assertEquals(net.minecraft.world.InteractionResult.PASS, ctx.result)
	}

	@Test
	fun `hud layer context resolves vanilla anchors and delegates registrations`() {
		val log = mutableListOf<String>()
		val registrar = object : HudLayerRegistrar {
			override fun addFirst(id: Identifier, layer: HudLayer) {
				log += "first:$id"
			}

			override fun addLast(id: Identifier, layer: HudLayer) {
				log += "last:$id"
			}

			override fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer) {
				log += "before:$anchor:$id"
			}

			override fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer) {
				log += "after:$anchor:$id"
			}

			override fun resolveAnchor(layer: VanillaHudLayer): Identifier =
				id("minecraft", layer.name.lowercase())
		}

		val ctx = RegisterHudLayersEventContext(registrar)
		val noopLayer = HudLayer { _, _ -> }
		ctx.addFirst(id("test", "bg"), noopLayer)
		ctx.addBefore(VanillaHudLayer.HOTBAR, id("test", "pre_hotbar"), noopLayer)
		ctx.addAfter(VanillaHudLayer.CROSSHAIR, id("test", "post_crosshair"), noopLayer)
		ctx.addLast(id("test", "fg"), noopLayer)

		assertEquals(
			listOf(
				"first:test:bg",
				"before:minecraft:hotbar:test:pre_hotbar",
				"after:minecraft:crosshair:test:post_crosshair",
				"last:test:fg",
			),
			log,
		)
	}

	@Test
	fun `event facades delegate to registered common and client event platforms`() {
		val commonEvents = TestCommonEventPlatform()
		val clientEvents = TestClientEventPlatform()
		Services.registerOverride(CorePlatform::class.java, TestCorePlatform(commonEvents))
		Services.registerOverride(CoreClientPlatform::class.java, TestCoreClientPlatform(clientEvents))

		// Common facades
		assertSame(commonEvents.commonSetup, ModLifecycleEvents.commonSetup)
		assertSame(commonEvents.tagsLoaded, CommonLifecycleEvents.tagsLoaded)
		assertSame(commonEvents.modifyCreativeTab, CreativeTabEvents.modifyContents)
		assertSame(commonEvents.modifyDefaultItemComponents, ItemComponentEvents.modifyDefaultComponents)
		assertSame(commonEvents.registerEntityAttributes, EntityAttributeEvents.registerAttributes)
		assertSame(commonEvents.registerServerReloadListeners, ReloadListenerEvents.registerServerListeners)
		assertSame(commonEvents.serverStarting, ServerLifecycleEvents.starting)
		assertSame(commonEvents.serverStarted, ServerLifecycleEvents.started)
		assertSame(commonEvents.serverStopping, ServerLifecycleEvents.stopping)
		assertSame(commonEvents.serverStopped, ServerLifecycleEvents.stopped)
		assertSame(commonEvents.syncDataPackContents, ServerLifecycleEvents.syncDataPackContents)
		assertSame(commonEvents.serverTickPre, ServerTickEvents.preServerTick)
		assertSame(commonEvents.serverTickPost, ServerTickEvents.postServerTick)
		assertSame(commonEvents.serverLevelTickPre, ServerTickEvents.preServerLevelTick)
		assertSame(commonEvents.serverLevelTickPost, ServerTickEvents.postServerLevelTick)
		assertSame(commonEvents.playerTickPre, PlayerTickEvents.prePlayerTick)
		assertSame(commonEvents.playerTickPost, PlayerTickEvents.postPlayerTick)
		assertSame(commonEvents.levelLoad, ServerLevelEvents.levelLoad)
		assertSame(commonEvents.levelUnload, ServerLevelEvents.levelUnload)
		assertSame(commonEvents.chunkLoad, ServerChunkEvents.chunkLoad)
		assertSame(commonEvents.chunkUnload, ServerChunkEvents.chunkUnload)
		assertSame(commonEvents.configurationStart, ServerConfigurationEvents.configurationStart)
		assertSame(commonEvents.playerServerJoin, ServerPlayerEvents.playerServerJoin)
		assertSame(commonEvents.playerServerLeave, ServerPlayerEvents.playerServerLeave)
		assertSame(commonEvents.playerServerClone, ServerPlayerEvents.playerClone)
		assertSame(commonEvents.playerServerAfterRespawn, ServerPlayerEvents.playerServerAfterRespawn)
		assertSame(commonEvents.playerServerChangeDimension, ServerPlayerEvents.playerChangeDimension)
		assertSame(commonEvents.playerBlockBreakBefore, ServerPlayerEvents.playerBlockBreakBefore)
		assertSame(commonEvents.playerBlockBreakAfter, ServerPlayerEvents.playerBlockBreakAfter)
		assertSame(commonEvents.playerBlockBreakCanceled, ServerPlayerEvents.playerBlockBreakCanceled)
		assertSame(commonEvents.playerUseBlock, PlayerInteractionEvents.useBlock)
		assertSame(commonEvents.playerUseItem, PlayerInteractionEvents.useItem)
		assertSame(commonEvents.playerAttackBlock, PlayerInteractionEvents.attackBlock)
		assertSame(commonEvents.playerUseEntity, PlayerInteractionEvents.useEntity)
		assertSame(commonEvents.playerAttackEntity, PlayerInteractionEvents.attackEntity)
		assertSame(commonEvents.playerBreakSpeed, PlayerMiningEvents.breakSpeed)
		assertSame(commonEvents.playerHarvestCheck, PlayerMiningEvents.harvestCheck)
		assertSame(commonEvents.playerStartMining, PlayerMiningEvents.startMining)
		assertSame(commonEvents.playerStopMining, PlayerMiningEvents.stopMining)
		assertSame(commonEvents.playerAbortMining, PlayerMiningEvents.abortMining)
		assertSame(commonEvents.blockPlace, BlockEvents.blockPlace)
		assertSame(commonEvents.entityStartTracking, EntityTrackingEvents.startTracking)
		assertSame(commonEvents.entityStopTracking, EntityTrackingEvents.stopTracking)
		assertSame(commonEvents.entityLoad, ServerEntityEvents.entityLoad)
		assertSame(commonEvents.entityUnload, ServerEntityEvents.entityUnload)
		assertSame(commonEvents.livingAllowDamage, ServerLivingEntityEvents.allowDamage)
		assertSame(commonEvents.livingAfterDamage, ServerLivingEntityEvents.afterDamage)
		assertSame(commonEvents.livingAllowDeath, ServerLivingEntityEvents.allowDeath)
		assertSame(commonEvents.livingAfterDeath, ServerLivingEntityEvents.afterDeath)
		assertSame(commonEvents.explosionStart, ExplosionEvents.start)
		assertSame(commonEvents.explosionDetonate, ExplosionEvents.detonate)
		assertSame(commonEvents.explosionAfterBlocks, ExplosionEvents.afterBlocks)

		// Client facades
		assertSame(clientEvents.clientSetup, ClientModLifecycleEvents.clientSetup)
		assertSame(clientEvents.registerClientReloadListeners, ClientReloadListenerEvents.registerClientListeners)
		assertSame(clientEvents.registerHudLayers, HudLayerEvents.registerLayers)
		assertSame(clientEvents.registerKeyMappings, KeyMappingEvents.registerKeyMappings)
		assertSame(clientEvents.registerMenuScreens, MenuScreenEvents.registerMenuScreens)
		assertSame(clientEvents.itemTooltip, ItemTooltipEvents.tooltip)
		assertSame(clientEvents.screenBeforeInit, ScreenEvents.beforeInit)
		assertSame(clientEvents.screenAfterInit, ScreenEvents.afterInit)
		assertSame(clientEvents.screenBeforeRender, ScreenEvents.beforeRender)
		assertSame(clientEvents.screenAfterRender, ScreenEvents.afterRender)
		assertSame(clientEvents.screenClose, ScreenEvents.close)
		assertSame(clientEvents.screenKeyPressed, ScreenEvents.keyPressed)
		assertSame(clientEvents.screenKeyReleased, ScreenEvents.keyReleased)
		assertSame(clientEvents.screenCharTyped, ScreenEvents.charTyped)
		assertSame(clientEvents.screenMouseClicked, ScreenEvents.mouseClicked)
		assertSame(clientEvents.screenMouseReleased, ScreenEvents.mouseReleased)
		assertSame(clientEvents.screenMouseScrolled, ScreenEvents.mouseScrolled)
		assertSame(clientEvents.clientStarted, ClientLifecycleEvents.started)
		assertSame(clientEvents.clientStopping, ClientLifecycleEvents.stopping)
		assertSame(clientEvents.clientTickPre, ClientTickEvents.preClientTick)
		assertSame(clientEvents.clientTickPost, ClientTickEvents.postClientTick)
		assertSame(clientEvents.clientLevelTickPre, ClientTickEvents.preClientLevelTick)
		assertSame(clientEvents.clientLevelTickPost, ClientTickEvents.postClientLevelTick)
		assertSame(clientEvents.clientLevelLoad, ClientLevelEvents.levelLoad)
		assertSame(clientEvents.clientPlayerJoin, ClientPlayerEvents.playerJoin)
		assertSame(clientEvents.clientPlayerLeave, ClientPlayerEvents.playerLeave)

		// End-to-end dispatch through facade
		var sawClientTags = false
		CommonLifecycleEvents.tagsLoaded.subscribe { ctx ->
			sawClientTags = ctx.client
		}
		CommonLifecycleEvents.tagsLoaded.invoke(TagsLoadedEventContext(RegistryAccess.EMPTY, client = true))
		assertTrue(sawClientTags)
	}

	private class TestCommonEventPlatform : CommonEventPlatform {
		override val commonSetup: Event<ModSetupEventContext> = event()
		override val tagsLoaded: Event<TagsLoadedEventContext> = event()
		override val modifyCreativeTab: Event<CreativeTabModifyEventContext> = event()
		override val modifyDefaultItemComponents: Event<ModifyDefaultItemComponentsEventContext> = event()
		override val registerEntityAttributes: Event<RegisterEntityAttributesEventContext> = event()
		override val registerServerReloadListeners: Event<RegisterServerReloadListenersEventContext> = event()
		override val serverTickPre: Event<ServerTickEventContext> = event()
		override val serverTickPost: Event<ServerTickEventContext> = event()
		override val serverLevelTickPre: Event<ServerLevelTickEventContext> = event()
		override val serverLevelTickPost: Event<ServerLevelTickEventContext> = event()
		override val playerTickPre: Event<PlayerTickEventContext> = event()
		override val playerTickPost: Event<PlayerTickEventContext> = event()
		override val serverStarting: Event<ServerLifecycleEventContext> = event()
		override val serverStarted: Event<ServerLifecycleEventContext> = event()
		override val serverStopping: Event<ServerLifecycleEventContext> = event()
		override val serverStopped: Event<ServerLifecycleEventContext> = event()
		override val syncDataPackContents: Event<ServerDatapackSyncEventContext> = event()
		override val levelLoad: Event<ServerLevelEventContext> = event()
		override val levelUnload: Event<ServerLevelEventContext> = event()
		override val chunkLoad: Event<ServerChunkLoadEventContext> = event()
		override val chunkUnload: Event<ServerChunkUnloadEventContext> = event()
		override val configurationStart: Event<ServerConfigurationConnectionEventContext> = event()
		override val playerServerJoin: Event<ServerPlayerConnectionEventContext> = event()
		override val playerServerLeave: Event<ServerPlayerConnectionEventContext> = event()
		override val playerServerClone: Event<ServerPlayerCloneEventContext> = event()
		override val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext> = event()
		override val playerServerChangeDimension: Event<ServerPlayerChangeDimensionEventContext> = event()
		override val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext> = event()
		override val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext> = event()
		override val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext> = event()
		override val playerUseBlock: Event<PlayerUseBlockEventContext> = event()
		override val playerUseItem: Event<PlayerUseItemEventContext> = event()
		override val playerAttackBlock: Event<PlayerAttackBlockEventContext> = event()
		override val playerUseEntity: Event<PlayerUseEntityEventContext> = event()
		override val playerAttackEntity: Event<PlayerAttackEntityEventContext> = event()
		override val playerBreakSpeed: Event<PlayerBreakSpeedEventContext> = event()
		override val playerHarvestCheck: Event<PlayerHarvestCheckEventContext> = event()
		override val playerStartMining: Event<PlayerStartMiningEventContext> = event()
		override val playerStopMining: Event<PlayerStopMiningEventContext> = event()
		override val playerAbortMining: Event<PlayerAbortMiningEventContext> = event()
		override val blockPlace: Event<BlockPlaceEventContext> = event()
		override val entityStartTracking: Event<EntityTrackingEventContext> = event()
		override val entityStopTracking: Event<EntityTrackingEventContext> = event()
		override val entityLoad: Event<ServerEntityEventContext> = event()
		override val entityUnload: Event<ServerEntityEventContext> = event()
		override val livingAllowDamage: Event<LivingAllowDamageEventContext> = event()
		override val livingAfterDamage: Event<LivingAfterDamageEventContext> = event()
		override val livingAllowDeath: Event<LivingAllowDeathEventContext> = event()
		override val livingAfterDeath: Event<LivingDeathEventContext> = event()
		override val explosionStart: Event<ExplosionStartEventContext> = event()
		override val explosionDetonate: Event<ExplosionDetonateEventContext> = event()
		override val explosionAfterBlocks: Event<ExplosionAfterBlocksEventContext> = event()
	}

	private class TestClientEventPlatform : ClientEventPlatform {
		override val clientSetup: Event<ModSetupEventContext> = event()
		override val registerClientReloadListeners: Event<RegisterClientReloadListenersEventContext> = event()
		override val registerHudLayers: Event<RegisterHudLayersEventContext> = event()
		override val registerKeyMappings: Event<RegisterKeyMappingsEventContext> = event()
		override val registerMenuScreens: Event<RegisterMenuScreensEventContext> = event()
		override val itemTooltip: Event<ItemTooltipEventContext> = event()
		override val screenBeforeInit: Event<ScreenInitEventContext> = event()
		override val screenAfterInit: Event<ScreenInitEventContext> = event()
		override val screenBeforeRender: Event<ScreenRenderEventContext> = event()
		override val screenAfterRender: Event<ScreenRenderEventContext> = event()
		override val screenClose: Event<ScreenCloseEventContext> = event()
		override val screenKeyPressed: Event<ScreenKeyEventContext> = event()
		override val screenKeyReleased: Event<ScreenKeyEventContext> = event()
		override val screenCharTyped: Event<ScreenCharTypedEventContext> = event()
		override val screenMouseClicked: Event<ScreenMouseButtonEventContext> = event()
		override val screenMouseReleased: Event<ScreenMouseButtonEventContext> = event()
		override val screenMouseScrolled: Event<ScreenMouseScrollEventContext> = event()
		override val clientStarted: Event<ClientLifecycleEventContext> = event()
		override val clientStopping: Event<ClientLifecycleEventContext> = event()
		override val clientTickPre: Event<ClientTickEventContext> = event()
		override val clientTickPost: Event<ClientTickEventContext> = event()
		override val clientLevelTickPre: Event<ClientLevelTickEventContext> = event()
		override val clientLevelTickPost: Event<ClientLevelTickEventContext> = event()
		override val clientLevelLoad: Event<ClientLevelEventContext> = event()
		override val clientPlayerJoin: Event<ClientPlayerJoinEventContext> = event()
		override val clientPlayerLeave: Event<ClientPlayerLeaveEventContext> = event()
	}

	private class TestCorePlatform(
		override val events: CommonEventPlatform,
	) : CorePlatform {
		override val runtime = CorePlatform.RuntimeInfo(RuntimeType.FABRIC, RuntimeEnvironment.CLIENT, true)
		override val paths = CorePlatform.PathsInfo(Path.of("game"), Path.of("config"), Path.of("mods"))
		override val mods: ModPlatform = object : ModPlatform {
			override val mods: Collection<ModInfo> = emptyList()
			override fun getMod(modId: String): ModInfo? = null
		}
		override val commandRegistration: Event<CommandRegistrationContext> = event()

		override fun <T : Any> createRegistry(registryKey: ResourceKey<out Registry<T>>): DeferredRegistry<T> =
			error("Unused in EventApiTest")
	}

	private class TestCoreClientPlatform(
		override val events: ClientEventPlatform,
	) : CoreClientPlatform {
		override val clientCommandRegistration: Event<ClientCommandRegistrationContext> = event()
		override val modConfigScreens: ModConfigScreenPlatform = object : ModConfigScreenPlatform {
			override fun register(modId: String, factory: ModConfigScreenFactory) = Unit
			override fun hasConfigScreen(modId: String): Boolean = false
			override fun createConfigScreen(modId: String, parent: Screen?): Screen? = null
			override fun getRegisteredModIds(): Set<String> = emptySet()
		}

		override fun <T : Entity> registerEntityRenderer(
			type: Supplier<out EntityType<out T>>,
			provider: EntityRendererProvider<T>,
		) = Unit

		override fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
			type: Supplier<out BlockEntityType<out T>>,
			provider: BlockEntityRendererProvider<T, S>,
		) = Unit
	}
}
