package dev.pandasystems.pandalib.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext;
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext;
import dev.pandasystems.pandalib.core.command.CommandRegistry;
import dev.pandasystems.pandalib.core.event.BlockEvents;
import dev.pandasystems.pandalib.core.event.BlockPlaceEventContext;
import dev.pandasystems.pandalib.core.event.Cancellable;
import dev.pandasystems.pandalib.core.event.CommonLifecycleEvents;
import dev.pandasystems.pandalib.core.event.CreativeTabEvents;
import dev.pandasystems.pandalib.core.event.CreativeTabModifyEventContext;
import dev.pandasystems.pandalib.core.event.EntityAttributeEvents;
import dev.pandasystems.pandalib.core.event.EntityTrackingEventContext;
import dev.pandasystems.pandalib.core.event.EntityTrackingEvents;
import dev.pandasystems.pandalib.core.event.Event;
import dev.pandasystems.pandalib.core.event.EventKt;
import dev.pandasystems.pandalib.core.event.EventPriority;
import dev.pandasystems.pandalib.core.event.ExplosionAfterBlocksEventContext;
import dev.pandasystems.pandalib.core.event.ExplosionDetonateEventContext;
import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import dev.pandasystems.pandalib.core.event.ExplosionStartEventContext;
import dev.pandasystems.pandalib.core.event.InteractionEventContext;
import dev.pandasystems.pandalib.core.event.ItemComponentEvents;
import dev.pandasystems.pandalib.core.event.LivingAfterDamageEventContext;
import dev.pandasystems.pandalib.core.event.LivingAllowDamageEventContext;
import dev.pandasystems.pandalib.core.event.LivingAllowDeathEventContext;
import dev.pandasystems.pandalib.core.event.LivingDeathEventContext;
import dev.pandasystems.pandalib.core.event.ModLifecycleEvents;
import dev.pandasystems.pandalib.core.event.ModSetupEventContext;
import dev.pandasystems.pandalib.core.event.ModifyDefaultItemComponentsEventContext;
import dev.pandasystems.pandalib.core.event.PlayerAbortMiningEventContext;
import dev.pandasystems.pandalib.core.event.PlayerAttackBlockEventContext;
import dev.pandasystems.pandalib.core.event.PlayerAttackEntityEventContext;
import dev.pandasystems.pandalib.core.event.PlayerBreakSpeedEventContext;
import dev.pandasystems.pandalib.core.event.PlayerHarvestCheckEventContext;
import dev.pandasystems.pandalib.core.event.PlayerInteractionEvents;
import dev.pandasystems.pandalib.core.event.PlayerMiningEvents;
import dev.pandasystems.pandalib.core.event.PlayerStartMiningEventContext;
import dev.pandasystems.pandalib.core.event.PlayerStopMiningEventContext;
import dev.pandasystems.pandalib.core.event.PlayerTickEventContext;
import dev.pandasystems.pandalib.core.event.PlayerTickEvents;
import dev.pandasystems.pandalib.core.event.PlayerUseBlockEventContext;
import dev.pandasystems.pandalib.core.event.PlayerUseEntityEventContext;
import dev.pandasystems.pandalib.core.event.PlayerUseItemEventContext;
import dev.pandasystems.pandalib.core.event.RegisterEntityAttributesEventContext;
import dev.pandasystems.pandalib.core.event.RegisterServerReloadListenersEventContext;
import dev.pandasystems.pandalib.core.event.ReloadListenerEvents;
import dev.pandasystems.pandalib.core.event.ServerChunkEvents;
import dev.pandasystems.pandalib.core.event.ServerChunkLoadEventContext;
import dev.pandasystems.pandalib.core.event.ServerChunkUnloadEventContext;
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext;
import dev.pandasystems.pandalib.core.event.ServerConfigurationEvents;
import dev.pandasystems.pandalib.core.event.ServerDatapackSyncEventContext;
import dev.pandasystems.pandalib.core.event.ServerEntityEventContext;
import dev.pandasystems.pandalib.core.event.ServerEntityEvents;
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext;
import dev.pandasystems.pandalib.core.event.ServerLevelTickEventContext;
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext;
import dev.pandasystems.pandalib.core.event.ServerLifecycleEvents;
import dev.pandasystems.pandalib.core.event.ServerLivingEntityEvents;
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerChangeDimensionEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerCloneEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerEvents;
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext;
import dev.pandasystems.pandalib.core.event.ServerTickEventContext;
import dev.pandasystems.pandalib.core.event.ServerTickEvents;
import dev.pandasystems.pandalib.core.event.Subscription;
import dev.pandasystems.pandalib.core.event.TagsLoadedEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientLevelEvents;
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEvents;
import dev.pandasystems.pandalib.core.event.client.ClientModLifecycleEvents;
import dev.pandasystems.pandalib.core.event.client.ClientPlayerEvents;
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientReloadListenerEvents;
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext;
import dev.pandasystems.pandalib.core.event.client.ClientTickEvents;
import dev.pandasystems.pandalib.core.event.client.HudLayerEvents;
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext;
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEvents;
import dev.pandasystems.pandalib.core.event.client.KeyMappingEvents;
import dev.pandasystems.pandalib.core.event.client.MenuScreenEvents;
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext;
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext;
import dev.pandasystems.pandalib.core.event.client.RegisterKeyMappingsEventContext;
import dev.pandasystems.pandalib.core.event.client.RegisterMenuScreensEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenCharTypedEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenCloseEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenEvents;
import dev.pandasystems.pandalib.core.event.client.ScreenInitEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenKeyEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenMouseButtonEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenMouseScrollEventContext;
import dev.pandasystems.pandalib.core.event.client.ScreenRenderEventContext;
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer;
import dev.pandasystems.pandalib.core.mod.LoadedMods;
import dev.pandasystems.pandalib.core.mod.ModConfigScreenPlatform;
import dev.pandasystems.pandalib.core.mod.ModDependency;
import dev.pandasystems.pandalib.core.mod.ModDependencyKind;
import dev.pandasystems.pandalib.core.mod.ModEnvironment;
import dev.pandasystems.pandalib.core.mod.ModImage;
import dev.pandasystems.pandalib.core.mod.ModInfo;
import dev.pandasystems.pandalib.core.mod.ModLinks;
import dev.pandasystems.pandalib.core.mod.ModLinksBuilder;
import dev.pandasystems.pandalib.core.mod.ModPerson;
import dev.pandasystems.pandalib.core.mod.ModPlatform;
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreenFactory;
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreens;
import dev.pandasystems.pandalib.core.platform.ClientEventPlatform;
import dev.pandasystems.pandalib.core.platform.CommonEventPlatform;
import dev.pandasystems.pandalib.core.platform.CoreClientPlatform;
import dev.pandasystems.pandalib.core.platform.CorePlatform;
import dev.pandasystems.pandalib.core.platform.MinecraftPaths;
import dev.pandasystems.pandalib.core.platform.MinecraftRuntime;
import dev.pandasystems.pandalib.core.platform.RuntimeEnvironment;
import dev.pandasystems.pandalib.core.platform.RuntimeType;
import dev.pandasystems.pandalib.core.platform.Services;
import dev.pandasystems.pandalib.core.registry.CompletableDeferredObject;
import dev.pandasystems.pandalib.core.registry.DeferredObject;
import dev.pandasystems.pandalib.core.registry.DeferredRegistry;
import dev.pandasystems.pandalib.core.registry.RegistryEntryFactory;
import dev.pandasystems.pandalib.core.rendering.RendererRegistry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class JavaInteropTest {

    @After
    public void cleanupOverrides() {
        Services.clearOverride(CorePlatform.class);
        Services.clearOverride(CoreClientPlatform.class);
    }

    @Test
    public void missingPlatformImplementationReportsClearError() {
        IllegalStateException ex = assertThrows(
            IllegalStateException.class,
            () -> Services.load(CorePlatform.class)
        );
        assertTrue(ex.getMessage().contains(CorePlatform.class.getName()));
    }

    @Test
    public void javaConsumersCanUseCoreFacadesWithoutCompanionOrUnit() {
        FakeCorePlatform platform = new FakeCorePlatform();
        FakeCoreClientPlatform clientPlatform = new FakeCoreClientPlatform();
        Services.registerOverride(CorePlatform.class, platform);
        Services.registerOverride(CoreClientPlatform.class, clientPlatform);

        // Runtime & Paths
        assertEquals(RuntimeType.FABRIC, MinecraftRuntime.getType());
        assertEquals(RuntimeEnvironment.CLIENT, MinecraftRuntime.getEnvironment());
        assertTrue(MinecraftRuntime.isClient());
        assertFalse(MinecraftRuntime.isServer());
        assertTrue(MinecraftRuntime.isFabric());
        assertFalse(MinecraftRuntime.isNeoForge());
        assertTrue(MinecraftRuntime.isDevelopmentEnvironment());
        assertEquals(Path.of("game"), MinecraftPaths.getGamePath());
        assertEquals(Path.of("config"), MinecraftPaths.getConfigPath());
        assertEquals(Path.of("mods"), MinecraftPaths.getModsPath());

        // Events: void SAM lambda without Unit.INSTANCE, default & explicit priority
        Subscription tickSub = ServerTickEvents.getPreServerTick().subscribe(ctx -> { });
        tickSub.unsubscribe();

        List<String> priorityOrder = new ArrayList<>();
        Subscription lowSub = CommonLifecycleEvents.getTagsLoaded().subscribe(EventPriority.LOW, ctx -> priorityOrder.add("low"));
        Subscription normalSub = CommonLifecycleEvents.getTagsLoaded().subscribe(ctx -> priorityOrder.add("normal"));
        Subscription highestSub = CommonLifecycleEvents.getTagsLoaded().subscribe(EventPriority.HIGHEST, ctx -> priorityOrder.add("highest"));
        CommonLifecycleEvents.getTagsLoaded().invoke(new TagsLoadedEventContext(RegistryAccess.EMPTY, false));
        assertEquals(List.of("highest", "normal", "low"), priorityOrder);
        lowSub.unsubscribe();
        normalSub.unsubscribe();
        highestSub.unsubscribe();

        // ModSetupEventContext + enqueueWork from Java
        AtomicBoolean setupWorkRan = new AtomicBoolean();
        Subscription commonSetupSub = ModLifecycleEvents.getCommonSetup()
            .subscribe(ctx -> ctx.enqueueWork(() -> setupWorkRan.set(true)));
        ModLifecycleEvents.getCommonSetup().invoke(new ModSetupEventContext());
        assertTrue(setupWorkRan.get());
        commonSetupSub.unsubscribe();

        // Cancellable interface from Java
        Cancellable customCancellable = new Cancellable() {
            private boolean canceled = false;

            @Override
            public boolean isCanceled() {
                return canceled;
            }

            @Override
            public void setCanceled(boolean canceled) {
                this.canceled = canceled;
            }
        };
        assertFalse(customCancellable.isCanceled());
        customCancellable.cancel();
        assertTrue(customCancellable.isCanceled());

        // InteractionEventContext from Java
        InteractionEventContext customInteraction = new InteractionEventContext() {
            private InteractionResult result = InteractionResult.PASS;

            @Override
            public InteractionResult getResult() {
                return result;
            }

            @Override
            public void setResult(InteractionResult result) {
                this.result = result;
            }
        };
        assertFalse(customInteraction.isCanceled());
        customInteraction.cancel(InteractionResult.SUCCESS);
        assertTrue(customInteraction.isCanceled());
        assertEquals(InteractionResult.SUCCESS, customInteraction.getResult());

        // Verify Wave 1, Wave 2, & Wave 3 common & client event facades are accessible as static getters from Java
        ServerLifecycleEvents.getSyncDataPackContents().subscribe(ctx -> { }).unsubscribe();
        ServerTickEvents.getPreServerLevelTick().subscribe(ctx -> { }).unsubscribe();
        ServerTickEvents.getPostServerLevelTick().subscribe(ctx -> { }).unsubscribe();
        PlayerTickEvents.getPrePlayerTick().subscribe(ctx -> { }).unsubscribe();
        PlayerTickEvents.getPostPlayerTick().subscribe(ctx -> { }).unsubscribe();
        ServerPlayerEvents.getPlayerClone().subscribe(ctx -> { }).unsubscribe();
        ServerPlayerEvents.getPlayerChangeDimension().subscribe(ctx -> { }).unsubscribe();
        EntityTrackingEvents.getStartTracking().subscribe(ctx -> { }).unsubscribe();
        EntityTrackingEvents.getStopTracking().subscribe(ctx -> { }).unsubscribe();

        PlayerInteractionEvents.getUseBlock().subscribe(ctx -> { }).unsubscribe();
        PlayerInteractionEvents.getUseItem().subscribe(ctx -> { }).unsubscribe();
        PlayerInteractionEvents.getAttackBlock().subscribe(ctx -> { }).unsubscribe();
        PlayerInteractionEvents.getUseEntity().subscribe(ctx -> { }).unsubscribe();
        PlayerInteractionEvents.getAttackEntity().subscribe(ctx -> { }).unsubscribe();
        PlayerMiningEvents.getBreakSpeed().subscribe(ctx -> {
            ctx.multiplySpeed(1.5f);
            ctx.addSpeed(0.5f);
        }).unsubscribe();
        PlayerMiningEvents.getHarvestCheck().subscribe(ctx -> ctx.setCanHarvest(true)).unsubscribe();
        PlayerMiningEvents.getStartMining().subscribe(Cancellable::cancel).unsubscribe();
        PlayerMiningEvents.getStopMining().subscribe(Cancellable::cancel).unsubscribe();
        PlayerMiningEvents.getAbortMining().subscribe(ctx -> { }).unsubscribe();
        BlockEvents.getBlockPlace().subscribe(ctx -> { }).unsubscribe();
        ServerEntityEvents.getEntityLoad().subscribe(ctx -> { }).unsubscribe();
        ServerEntityEvents.getEntityUnload().subscribe(ctx -> { }).unsubscribe();
        ServerLivingEntityEvents.getAllowDamage().subscribe(ctx -> { }).unsubscribe();
        ServerLivingEntityEvents.getAfterDamage().subscribe(ctx -> { }).unsubscribe();
        ServerLivingEntityEvents.getAllowDeath().subscribe(ctx -> { }).unsubscribe();
        ServerLivingEntityEvents.getAfterDeath().subscribe(ctx -> { }).unsubscribe();
        ServerChunkEvents.getChunkLoad().subscribe(ctx -> { }).unsubscribe();
        ServerChunkEvents.getChunkUnload().subscribe(ctx -> { }).unsubscribe();
        ExplosionEvents.getStart().subscribe(ctx -> { }).unsubscribe();
        ExplosionEvents.getDetonate().subscribe(ctx -> { }).unsubscribe();
        ExplosionEvents.getAfterBlocks().subscribe(ctx -> {
            ctx.getLevel();
            ctx.getCenter();
            ctx.getRadius();
            ctx.getAffectedBlocks();
        }).unsubscribe();

        ResourceKey<CreativeModeTab> testTabKey = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB,
            Identifier.fromNamespaceAndPath("javatest", "tab")
        );
        CreativeTabEvents.getModifyContents().subscribe(ctx -> { }).unsubscribe();
        CreativeTabEvents.modifyContents(testTabKey, ctx -> { }).unsubscribe();
        CreativeTabEvents.modifyContents(testTabKey, EventPriority.HIGH, ctx -> { }).unsubscribe();
        ItemComponentEvents.getModifyDefaultComponents().subscribe(ctx -> { }).unsubscribe();
        EntityAttributeEvents.getRegisterAttributes().subscribe(ctx -> { }).unsubscribe();
        ReloadListenerEvents.getRegisterServerListeners().subscribe(ctx -> { }).unsubscribe();

        ClientModLifecycleEvents.getClientSetup().subscribe(ctx -> { }).unsubscribe();
        ClientReloadListenerEvents.getRegisterClientListeners().subscribe(ctx -> { }).unsubscribe();
        HudLayerEvents.getRegisterLayers().subscribe(ctx ->
            ctx.addAfter(VanillaHudLayer.HOTBAR, Identifier.fromNamespaceAndPath("javatest", "hud"), (gfx, dt) -> { })
        ).unsubscribe();
        KeyMappingEvents.getRegisterKeyMappings().subscribe(ctx -> { }).unsubscribe();
        MenuScreenEvents.getRegisterMenuScreens().subscribe(ctx -> { }).unsubscribe();
        ItemTooltipEvents.getTooltip().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getBeforeInit().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getAfterInit().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getBeforeRender().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getAfterRender().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getClose().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getKeyPressed().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getKeyReleased().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getCharTyped().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getMouseClicked().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getMouseReleased().subscribe(ctx -> { }).unsubscribe();
        ScreenEvents.getMouseScrolled().subscribe(ctx -> { }).unsubscribe();
        ClientLifecycleEvents.getStarted().subscribe(ctx -> { }).unsubscribe();
        ClientLifecycleEvents.getStopping().subscribe(ctx -> { }).unsubscribe();
        ClientTickEvents.getPreClientTick().subscribe(ctx -> { }).unsubscribe();
        ClientTickEvents.getPostClientTick().subscribe(ctx -> { }).unsubscribe();
        ClientTickEvents.getPreClientLevelTick().subscribe(ctx -> { }).unsubscribe();
        ClientTickEvents.getPostClientLevelTick().subscribe(ctx -> { }).unsubscribe();
        ClientLevelEvents.getLevelLoad().subscribe(ctx -> { }).unsubscribe();
        ClientPlayerEvents.getPlayerJoin().subscribe(ctx -> { }).unsubscribe();
        ClientPlayerEvents.getPlayerLeave().subscribe(ctx -> { }).unsubscribe();

        ServerConfigurationPacketListener dummyListener = (ServerConfigurationPacketListener) Proxy.newProxyInstance(
            ServerConfigurationPacketListener.class.getClassLoader(),
            new Class<?>[]{ServerConfigurationPacketListener.class},
            (proxy, method, args) -> null
        );
        AtomicInteger configEvents = new AtomicInteger();
        Subscription configSub = ServerConfigurationEvents.getConfigurationStart()
            .subscribe(ctx -> configEvents.incrementAndGet());
        ServerConfigurationEvents.getConfigurationStart()
            .invoke(new ServerConfigurationConnectionEventContext(dummyListener));
        assertEquals(1, configEvents.get());
        configSub.unsubscribe();
        ServerConfigurationEvents.getConfigurationStart()
            .invoke(new ServerConfigurationConnectionEventContext(dummyListener));
        assertEquals(1, configEvents.get());

        // Commands: @JvmOverloads default & explicit CommandSelection, void SAM listener
        AtomicBoolean allRan = new AtomicBoolean();
        AtomicBoolean dedicatedOnlyRan = new AtomicBoolean();
        CommandRegistry.register(ctx -> {
            ctx.register(LiteralArgumentBuilder.literal("java_cmd"));
            allRan.set(true);
        });
        CommandRegistry.register(Commands.CommandSelection.DEDICATED, ctx -> dedicatedOnlyRan.set(true));

        CommandBuildContext buildContext = (CommandBuildContext) Proxy.newProxyInstance(
            CommandBuildContext.class.getClassLoader(),
            new Class<?>[]{CommandBuildContext.class},
            (proxy, method, args) -> null
        );
        platform.commandRegistration.invoke(new CommandRegistrationContext(
            new CommandDispatcher<>(),
            buildContext,
            Commands.CommandSelection.INTEGRATED
        ));
        assertTrue(allRan.get());
        assertFalse(dedicatedOnlyRan.get());

        // DeferredRegistry & DeferredObject (Supplier + BindListener SAM)
        ResourceKey<Registry<String>> registryKey = ResourceKey.createRegistryKey(
            Identifier.fromNamespaceAndPath("javatest", "strings")
        );
        DeferredRegistry<String> strings = DeferredRegistry.create(registryKey);
        Identifier entryId = Identifier.fromNamespaceAndPath("javatest", "example");
        DeferredObject<String> obj = strings.register(entryId, key -> "bound:" + key.identifier());
        AtomicReference<String> boundValue = new AtomicReference<>();
        obj.onBind(boundValue::set);
        strings.finalizeRegistration();
        assertEquals("bound:javatest:example", boundValue.get());
        assertEquals("bound:javatest:example", obj.get());

        // RendererRegistry Supplier overload works in Java without kotlin.jvm.functions.Function0
        Supplier<EntityType<Entity>> dummySupplier = () -> null;
        assertEquals(0, clientPlatform.entityRendererCalls);
        RendererRegistry.registerEntityRenderer(dummySupplier, ctx -> null);
        assertEquals(1, clientPlatform.entityRendererCalls);

        // LoadedMods & ModInfo
        assertEquals(1, LoadedMods.getCount());
        assertTrue(LoadedMods.isLoaded("pandalib"));
        assertFalse(LoadedMods.isLoaded("missing"));
        assertTrue(LoadedMods.find("pandalib").isPresent());
        assertFalse(LoadedMods.find("missing").isPresent());
        ModInfo mod = LoadedMods.require("pandalib");
        assertEquals("PandaLib", mod.getDisplayName());
        assertEquals("https://example.com", mod.getLinks().getHomepage());
        assertEquals("https://discord.gg/example", mod.getLinks().getDiscord());
        assertNotNull(mod.getIcon());
        assertArrayEquals(new byte[]{1, 2, 3}, mod.getIcon().readBytes());
        assertNotNull(mod.getBanner());

        // ModConfigScreens
        assertFalse(ModConfigScreens.hasConfigScreen("pandalib"));
        AtomicInteger factoryCalls = new AtomicInteger();
        ModConfigScreens.register("pandalib", parent -> {
            factoryCalls.incrementAndGet();
            return null;
        });
        assertTrue(ModConfigScreens.hasConfigScreen("pandalib"));
        assertTrue(ModConfigScreens.getModIdsWithConfigScreens().contains("pandalib"));
        assertNull(ModConfigScreens.createConfigScreen("pandalib"));
        assertNull(ModConfigScreens.createConfigScreen("pandalib", null));
        assertEquals(2, factoryCalls.get());
    }

    private static final class FakeCommonEventPlatform implements CommonEventPlatform {
        final Event<ModSetupEventContext> commonSetup = EventKt.event();
        final Event<TagsLoadedEventContext> tagsLoaded = EventKt.event();
        final Event<CreativeTabModifyEventContext> modifyCreativeTab = EventKt.event();
        final Event<ModifyDefaultItemComponentsEventContext> modifyDefaultItemComponents = EventKt.event();
        final Event<RegisterEntityAttributesEventContext> registerEntityAttributes = EventKt.event();
        final Event<RegisterServerReloadListenersEventContext> registerServerReloadListeners = EventKt.event();
        final Event<ServerTickEventContext> serverTickPre = EventKt.event();
        final Event<ServerTickEventContext> serverTickPost = EventKt.event();
        final Event<ServerLevelTickEventContext> serverLevelTickPre = EventKt.event();
        final Event<ServerLevelTickEventContext> serverLevelTickPost = EventKt.event();
        final Event<PlayerTickEventContext> playerTickPre = EventKt.event();
        final Event<PlayerTickEventContext> playerTickPost = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStarting = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStarted = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStopping = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStopped = EventKt.event();
        final Event<ServerDatapackSyncEventContext> syncDataPackContents = EventKt.event();
        final Event<ServerLevelEventContext> levelLoad = EventKt.event();
        final Event<ServerLevelEventContext> levelUnload = EventKt.event();
        final Event<ServerChunkLoadEventContext> chunkLoad = EventKt.event();
        final Event<ServerChunkUnloadEventContext> chunkUnload = EventKt.event();
        final Event<ServerConfigurationConnectionEventContext> configurationStart = EventKt.event();
        final Event<ServerPlayerConnectionEventContext> playerServerJoin = EventKt.event();
        final Event<ServerPlayerConnectionEventContext> playerServerLeave = EventKt.event();
        final Event<ServerPlayerCloneEventContext> playerServerClone = EventKt.event();
        final Event<ServerPlayerRespawnEventContext> playerServerAfterRespawn = EventKt.event();
        final Event<ServerPlayerChangeDimensionEventContext> playerServerChangeDimension = EventKt.event();
        final Event<ServerPlayerBlockBreakEventContext> playerBlockBreakBefore = EventKt.event();
        final Event<ServerPlayerBlockBreakEventContext> playerBlockBreakAfter = EventKt.event();
        final Event<ServerPlayerBlockBreakEventContext> playerBlockBreakCanceled = EventKt.event();
        final Event<PlayerUseBlockEventContext> playerUseBlock = EventKt.event();
        final Event<PlayerUseItemEventContext> playerUseItem = EventKt.event();
        final Event<PlayerAttackBlockEventContext> playerAttackBlock = EventKt.event();
        final Event<PlayerUseEntityEventContext> playerUseEntity = EventKt.event();
        final Event<PlayerAttackEntityEventContext> playerAttackEntity = EventKt.event();
        final Event<PlayerBreakSpeedEventContext> playerBreakSpeed = EventKt.event();
        final Event<PlayerHarvestCheckEventContext> playerHarvestCheck = EventKt.event();
        final Event<PlayerStartMiningEventContext> playerStartMining = EventKt.event();
        final Event<PlayerStopMiningEventContext> playerStopMining = EventKt.event();
        final Event<PlayerAbortMiningEventContext> playerAbortMining = EventKt.event();
        final Event<BlockPlaceEventContext> blockPlace = EventKt.event();
        final Event<EntityTrackingEventContext> entityStartTracking = EventKt.event();
        final Event<EntityTrackingEventContext> entityStopTracking = EventKt.event();
        final Event<ServerEntityEventContext> entityLoad = EventKt.event();
        final Event<ServerEntityEventContext> entityUnload = EventKt.event();
        final Event<LivingAllowDamageEventContext> livingAllowDamage = EventKt.event();
        final Event<LivingAfterDamageEventContext> livingAfterDamage = EventKt.event();
        final Event<LivingAllowDeathEventContext> livingAllowDeath = EventKt.event();
        final Event<LivingDeathEventContext> livingAfterDeath = EventKt.event();
        final Event<ExplosionStartEventContext> explosionStart = EventKt.event();
        final Event<ExplosionDetonateEventContext> explosionDetonate = EventKt.event();
        final Event<ExplosionAfterBlocksEventContext> explosionAfterBlocks = EventKt.event();

        @Override public Event<ModSetupEventContext> getCommonSetup() { return commonSetup; }
        @Override public Event<TagsLoadedEventContext> getTagsLoaded() { return tagsLoaded; }
        @Override public Event<CreativeTabModifyEventContext> getModifyCreativeTab() { return modifyCreativeTab; }
        @Override public Event<ModifyDefaultItemComponentsEventContext> getModifyDefaultItemComponents() { return modifyDefaultItemComponents; }
        @Override public Event<RegisterEntityAttributesEventContext> getRegisterEntityAttributes() { return registerEntityAttributes; }
        @Override public Event<RegisterServerReloadListenersEventContext> getRegisterServerReloadListeners() { return registerServerReloadListeners; }
        @Override public Event<ServerTickEventContext> getServerTickPre() { return serverTickPre; }
        @Override public Event<ServerTickEventContext> getServerTickPost() { return serverTickPost; }
        @Override public Event<ServerLevelTickEventContext> getServerLevelTickPre() { return serverLevelTickPre; }
        @Override public Event<ServerLevelTickEventContext> getServerLevelTickPost() { return serverLevelTickPost; }
        @Override public Event<PlayerTickEventContext> getPlayerTickPre() { return playerTickPre; }
        @Override public Event<PlayerTickEventContext> getPlayerTickPost() { return playerTickPost; }
        @Override public Event<ServerLifecycleEventContext> getServerStarting() { return serverStarting; }
        @Override public Event<ServerLifecycleEventContext> getServerStarted() { return serverStarted; }
        @Override public Event<ServerLifecycleEventContext> getServerStopping() { return serverStopping; }
        @Override public Event<ServerLifecycleEventContext> getServerStopped() { return serverStopped; }
        @Override public Event<ServerDatapackSyncEventContext> getSyncDataPackContents() { return syncDataPackContents; }
        @Override public Event<ServerLevelEventContext> getLevelLoad() { return levelLoad; }
        @Override public Event<ServerLevelEventContext> getLevelUnload() { return levelUnload; }
        @Override public Event<ServerChunkLoadEventContext> getChunkLoad() { return chunkLoad; }
        @Override public Event<ServerChunkUnloadEventContext> getChunkUnload() { return chunkUnload; }
        @Override public Event<ServerConfigurationConnectionEventContext> getConfigurationStart() { return configurationStart; }
        @Override public Event<ServerPlayerConnectionEventContext> getPlayerServerJoin() { return playerServerJoin; }
        @Override public Event<ServerPlayerConnectionEventContext> getPlayerServerLeave() { return playerServerLeave; }
        @Override public Event<ServerPlayerCloneEventContext> getPlayerServerClone() { return playerServerClone; }
        @Override public Event<ServerPlayerRespawnEventContext> getPlayerServerAfterRespawn() { return playerServerAfterRespawn; }
        @Override public Event<ServerPlayerChangeDimensionEventContext> getPlayerServerChangeDimension() { return playerServerChangeDimension; }
        @Override public Event<ServerPlayerBlockBreakEventContext> getPlayerBlockBreakBefore() { return playerBlockBreakBefore; }
        @Override public Event<ServerPlayerBlockBreakEventContext> getPlayerBlockBreakAfter() { return playerBlockBreakAfter; }
        @Override public Event<ServerPlayerBlockBreakEventContext> getPlayerBlockBreakCanceled() { return playerBlockBreakCanceled; }
        @Override public Event<PlayerUseBlockEventContext> getPlayerUseBlock() { return playerUseBlock; }
        @Override public Event<PlayerUseItemEventContext> getPlayerUseItem() { return playerUseItem; }
        @Override public Event<PlayerAttackBlockEventContext> getPlayerAttackBlock() { return playerAttackBlock; }
        @Override public Event<PlayerUseEntityEventContext> getPlayerUseEntity() { return playerUseEntity; }
        @Override public Event<PlayerAttackEntityEventContext> getPlayerAttackEntity() { return playerAttackEntity; }
        @Override public Event<PlayerBreakSpeedEventContext> getPlayerBreakSpeed() { return playerBreakSpeed; }
        @Override public Event<PlayerHarvestCheckEventContext> getPlayerHarvestCheck() { return playerHarvestCheck; }
        @Override public Event<PlayerStartMiningEventContext> getPlayerStartMining() { return playerStartMining; }
        @Override public Event<PlayerStopMiningEventContext> getPlayerStopMining() { return playerStopMining; }
        @Override public Event<PlayerAbortMiningEventContext> getPlayerAbortMining() { return playerAbortMining; }
        @Override public Event<BlockPlaceEventContext> getBlockPlace() { return blockPlace; }
        @Override public Event<EntityTrackingEventContext> getEntityStartTracking() { return entityStartTracking; }
        @Override public Event<EntityTrackingEventContext> getEntityStopTracking() { return entityStopTracking; }
        @Override public Event<ServerEntityEventContext> getEntityLoad() { return entityLoad; }
        @Override public Event<ServerEntityEventContext> getEntityUnload() { return entityUnload; }
        @Override public Event<LivingAllowDamageEventContext> getLivingAllowDamage() { return livingAllowDamage; }
        @Override public Event<LivingAfterDamageEventContext> getLivingAfterDamage() { return livingAfterDamage; }
        @Override public Event<LivingAllowDeathEventContext> getLivingAllowDeath() { return livingAllowDeath; }
        @Override public Event<LivingDeathEventContext> getLivingAfterDeath() { return livingAfterDeath; }
        @Override public Event<ExplosionStartEventContext> getExplosionStart() { return explosionStart; }
        @Override public Event<ExplosionDetonateEventContext> getExplosionDetonate() { return explosionDetonate; }
        @Override public Event<ExplosionAfterBlocksEventContext> getExplosionAfterBlocks() { return explosionAfterBlocks; }
    }

    private static final class FakeClientEventPlatform implements ClientEventPlatform {
        final Event<ModSetupEventContext> clientSetup = EventKt.event();
        final Event<RegisterClientReloadListenersEventContext> registerClientReloadListeners = EventKt.event();
        final Event<RegisterHudLayersEventContext> registerHudLayers = EventKt.event();
        final Event<RegisterKeyMappingsEventContext> registerKeyMappings = EventKt.event();
        final Event<RegisterMenuScreensEventContext> registerMenuScreens = EventKt.event();
        final Event<ItemTooltipEventContext> itemTooltip = EventKt.event();
        final Event<ScreenInitEventContext> screenBeforeInit = EventKt.event();
        final Event<ScreenInitEventContext> screenAfterInit = EventKt.event();
        final Event<ScreenRenderEventContext> screenBeforeRender = EventKt.event();
        final Event<ScreenRenderEventContext> screenAfterRender = EventKt.event();
        final Event<ScreenCloseEventContext> screenClose = EventKt.event();
        final Event<ScreenKeyEventContext> screenKeyPressed = EventKt.event();
        final Event<ScreenKeyEventContext> screenKeyReleased = EventKt.event();
        final Event<ScreenCharTypedEventContext> screenCharTyped = EventKt.event();
        final Event<ScreenMouseButtonEventContext> screenMouseClicked = EventKt.event();
        final Event<ScreenMouseButtonEventContext> screenMouseReleased = EventKt.event();
        final Event<ScreenMouseScrollEventContext> screenMouseScrolled = EventKt.event();
        final Event<ClientLifecycleEventContext> clientStarted = EventKt.event();
        final Event<ClientLifecycleEventContext> clientStopping = EventKt.event();
        final Event<ClientTickEventContext> clientTickPre = EventKt.event();
        final Event<ClientTickEventContext> clientTickPost = EventKt.event();
        final Event<ClientLevelTickEventContext> clientLevelTickPre = EventKt.event();
        final Event<ClientLevelTickEventContext> clientLevelTickPost = EventKt.event();
        final Event<ClientLevelEventContext> clientLevelLoad = EventKt.event();
        final Event<ClientPlayerJoinEventContext> clientPlayerJoin = EventKt.event();
        final Event<ClientPlayerLeaveEventContext> clientPlayerLeave = EventKt.event();

        @Override public Event<ModSetupEventContext> getClientSetup() { return clientSetup; }
        @Override public Event<RegisterClientReloadListenersEventContext> getRegisterClientReloadListeners() { return registerClientReloadListeners; }
        @Override public Event<RegisterHudLayersEventContext> getRegisterHudLayers() { return registerHudLayers; }
        @Override public Event<RegisterKeyMappingsEventContext> getRegisterKeyMappings() { return registerKeyMappings; }
        @Override public Event<RegisterMenuScreensEventContext> getRegisterMenuScreens() { return registerMenuScreens; }
        @Override public Event<ItemTooltipEventContext> getItemTooltip() { return itemTooltip; }
        @Override public Event<ScreenInitEventContext> getScreenBeforeInit() { return screenBeforeInit; }
        @Override public Event<ScreenInitEventContext> getScreenAfterInit() { return screenAfterInit; }
        @Override public Event<ScreenRenderEventContext> getScreenBeforeRender() { return screenBeforeRender; }
        @Override public Event<ScreenRenderEventContext> getScreenAfterRender() { return screenAfterRender; }
        @Override public Event<ScreenCloseEventContext> getScreenClose() { return screenClose; }
        @Override public Event<ScreenKeyEventContext> getScreenKeyPressed() { return screenKeyPressed; }
        @Override public Event<ScreenKeyEventContext> getScreenKeyReleased() { return screenKeyReleased; }
        @Override public Event<ScreenCharTypedEventContext> getScreenCharTyped() { return screenCharTyped; }
        @Override public Event<ScreenMouseButtonEventContext> getScreenMouseClicked() { return screenMouseClicked; }
        @Override public Event<ScreenMouseButtonEventContext> getScreenMouseReleased() { return screenMouseReleased; }
        @Override public Event<ScreenMouseScrollEventContext> getScreenMouseScrolled() { return screenMouseScrolled; }
        @Override public Event<ClientLifecycleEventContext> getClientStarted() { return clientStarted; }
        @Override public Event<ClientLifecycleEventContext> getClientStopping() { return clientStopping; }
        @Override public Event<ClientTickEventContext> getClientTickPre() { return clientTickPre; }
        @Override public Event<ClientTickEventContext> getClientTickPost() { return clientTickPost; }
        @Override public Event<ClientLevelTickEventContext> getClientLevelTickPre() { return clientLevelTickPre; }
        @Override public Event<ClientLevelTickEventContext> getClientLevelTickPost() { return clientLevelTickPost; }
        @Override public Event<ClientLevelEventContext> getClientLevelLoad() { return clientLevelLoad; }
        @Override public Event<ClientPlayerJoinEventContext> getClientPlayerJoin() { return clientPlayerJoin; }
        @Override public Event<ClientPlayerLeaveEventContext> getClientPlayerLeave() { return clientPlayerLeave; }
    }

    private static final class FakeModImage implements ModImage {
        private final String path;
        private final byte[] bytes;

        FakeModImage(String path, byte[] bytes) {
            this.path = path;
            this.bytes = bytes;
        }

        @Override public String getPath() { return path; }
        @Override public InputStream openStream() { return new ByteArrayInputStream(bytes); }
    }

    private static final class FakeModInfo implements ModInfo {
        private final ModLinks links = new ModLinksBuilder()
            .homepage("https://example.com")
            .put("modmenu.discord", "https://discord.gg/example")
            .build();
        private final ModImage icon = new FakeModImage("assets/pandalib/icon.png", new byte[]{1, 2, 3});
        private final ModImage banner = new FakeModImage("assets/pandalib/banner.png", new byte[]{4, 5, 6});

        @Override public String getId() { return "pandalib"; }
        @Override public String getDisplayName() { return "PandaLib"; }
        @Override public String getVersion() { return "1.0.0"; }
        @Override public String getDescription() { return "Test mod"; }
        @Override public List<ModPerson> getAuthors() { return List.of(new ModPerson("Panda")); }
        @Override public List<ModPerson> getContributors() { return List.of(); }
        @Override public String getCredits() { return null; }
        @Override public List<String> getLicenses() { return List.of("LGPL-3.0"); }
        @Override public ModEnvironment getEnvironment() { return ModEnvironment.BOTH; }
        @Override public ModLinks getLinks() { return links; }
        @Override public ModImage getIcon() { return icon; }
        @Override public ModImage getBanner() { return banner; }
        @Override public Set<String> getProvides() { return Set.of(); }
        @Override public List<ModDependency> getDependencies() {
            return List.of(new ModDependency("minecraft", ModDependencyKind.REQUIRED, "26.2"));
        }
        @Override public String getParentModId() { return null; }
        @Override public Set<String> getNestedModIds() { return Set.of(); }
        @Override public boolean isBuiltin() { return false; }
        @Override public List<Path> getRootPaths() { return List.of(); }
        @Override public Map<String, Object> getCustomProperties() { return Map.of(); }
        @Override public Path findPath(String path) { return null; }
        @Override public InputStream openResource(String path) { return null; }
    }

    private static final class FakeCorePlatform implements CorePlatform {
        final Event<CommandRegistrationContext> commandRegistration = EventKt.event();
        final FakeCommonEventPlatform events = new FakeCommonEventPlatform();
        final FakeModInfo pandaMod = new FakeModInfo();
        final ModPlatform mods = new ModPlatform() {
            @Override
            public Collection<ModInfo> getMods() {
                return List.of(pandaMod);
            }

            @Override
            public ModInfo getMod(String modId) {
                return "pandalib".equals(modId) ? pandaMod : null;
            }
        };

        @Override
        public RuntimeInfo getRuntime() {
            return new RuntimeInfo(RuntimeType.FABRIC, RuntimeEnvironment.CLIENT, true);
        }

        @Override
        public PathsInfo getPaths() {
            return new PathsInfo(Path.of("game"), Path.of("config"), Path.of("mods"));
        }

        @Override
        public ModPlatform getMods() {
            return mods;
        }

        @Override
        public <T> DeferredRegistry<T> createRegistry(ResourceKey<? extends Registry<T>> registryKey) {
            return new DeferredRegistry<>() {
                private final List<Runnable> pending = new ArrayList<>();

                @Override
                public <I extends T> DeferredObject<I> register(Identifier key, RegistryEntryFactory<T, ? extends I> provider) {
                    CompletableDeferredObject<I> deferred = new CompletableDeferredObject<>(key);
                    pending.add(() -> deferred.bind(provider.create(ResourceKey.create(registryKey, key))));
                    return deferred;
                }

                @Override
                public void finalizeRegistration() {
                    pending.forEach(Runnable::run);
                    pending.clear();
                }
            };
        }

        @Override
        public Event<CommandRegistrationContext> getCommandRegistration() {
            return commandRegistration;
        }

        @Override
        public CommonEventPlatform getEvents() {
            return events;
        }
    }

    private static final class FakeCoreClientPlatform implements CoreClientPlatform {
        final Event<ClientCommandRegistrationContext> clientCommandRegistration = EventKt.event();
        final FakeClientEventPlatform events = new FakeClientEventPlatform();
        final Map<String, ModConfigScreenFactory> configScreens = new LinkedHashMap<>();
        final ModConfigScreenPlatform modConfigScreens = new ModConfigScreenPlatform() {
            @Override
            public void register(String modId, ModConfigScreenFactory factory) {
                configScreens.put(modId, factory);
            }

            @Override
            public boolean hasConfigScreen(String modId) {
                return configScreens.containsKey(modId);
            }

            @Override
            public Screen createConfigScreen(String modId, Screen parent) {
                ModConfigScreenFactory factory = configScreens.get(modId);
                return factory == null ? null : factory.create(parent);
            }

            @Override
            public Set<String> getRegisteredModIds() {
                return Set.copyOf(configScreens.keySet());
            }
        };
        int entityRendererCalls = 0;

        @Override
        public Event<ClientCommandRegistrationContext> getClientCommandRegistration() {
            return clientCommandRegistration;
        }

        @Override
        public ClientEventPlatform getEvents() {
            return events;
        }

        @Override
        public ModConfigScreenPlatform getModConfigScreens() {
            return modConfigScreens;
        }

        @Override
        public <T extends Entity> void registerEntityRenderer(
            Supplier<? extends EntityType<? extends T>> type,
            EntityRendererProvider<T> provider
        ) {
            entityRendererCalls++;
        }

        @Override
        public <T extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(
            Supplier<? extends BlockEntityType<? extends T>> type,
            BlockEntityRendererProvider<T, S> provider
        ) {
        }
    }
}
