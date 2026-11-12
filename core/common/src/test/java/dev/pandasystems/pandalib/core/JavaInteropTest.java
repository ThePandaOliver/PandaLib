package dev.pandasystems.pandalib.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext;
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext;
import dev.pandasystems.pandalib.core.command.CommandRegistry;
import dev.pandasystems.pandalib.core.event.Event;
import dev.pandasystems.pandalib.core.event.EventKt;
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext;
import dev.pandasystems.pandalib.core.event.ServerConfigurationEvents;
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext;
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext;
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext;
import dev.pandasystems.pandalib.core.event.ServerTickEventContext;
import dev.pandasystems.pandalib.core.event.ServerTickEvents;
import dev.pandasystems.pandalib.core.event.Subscription;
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
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.After;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

        // Events: void SAM lambda without Unit.INSTANCE
        Subscription tickSub = ServerTickEvents.getPreServerTick().subscribe(ctx -> { });
        tickSub.unsubscribe();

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
    }

    private static final class FakeCorePlatform implements CorePlatform {
        final Event<CommandRegistrationContext> commandRegistration = EventKt.event();
        final Event<ServerTickEventContext> serverTickPre = EventKt.event();
        final Event<ServerTickEventContext> serverTickPost = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStarting = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStarted = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStopping = EventKt.event();
        final Event<ServerLifecycleEventContext> serverStopped = EventKt.event();
        final Event<ServerLevelEventContext> levelLoad = EventKt.event();
        final Event<ServerLevelEventContext> levelUnload = EventKt.event();
        final Event<ServerConfigurationConnectionEventContext> configurationStart = EventKt.event();
        final Event<ServerPlayerConnectionEventContext> playerServerJoin = EventKt.event();
        final Event<ServerPlayerConnectionEventContext> playerServerLeave = EventKt.event();
        final Event<ServerPlayerRespawnEventContext> playerServerAfterRespawn = EventKt.event();
        final Event<ServerPlayerBlockBreakEventContext> playerBlockBreakBefore = EventKt.event();
        final Event<ServerPlayerBlockBreakEventContext> playerBlockBreakAfter = EventKt.event();
        final Event<ServerPlayerBlockBreakEventContext> playerBlockBreakCanceled = EventKt.event();

        @Override
        public RuntimeInfo getRuntime() {
            return new RuntimeInfo(RuntimeType.FABRIC, RuntimeEnvironment.CLIENT, true);
        }

        @Override
        public PathsInfo getPaths() {
            return new PathsInfo(Path.of("game"), Path.of("config"), Path.of("mods"));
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

        @Override public Event<CommandRegistrationContext> getCommandRegistration() { return commandRegistration; }
        @Override public Event<ServerTickEventContext> getServerTickPre() { return serverTickPre; }
        @Override public Event<ServerTickEventContext> getServerTickPost() { return serverTickPost; }
        @Override public Event<ServerLifecycleEventContext> getServerStarting() { return serverStarting; }
        @Override public Event<ServerLifecycleEventContext> getServerStarted() { return serverStarted; }
        @Override public Event<ServerLifecycleEventContext> getServerStopping() { return serverStopping; }
        @Override public Event<ServerLifecycleEventContext> getServerStopped() { return serverStopped; }
        @Override public Event<ServerLevelEventContext> getLevelLoad() { return levelLoad; }
        @Override public Event<ServerLevelEventContext> getLevelUnload() { return levelUnload; }
        @Override public Event<ServerConfigurationConnectionEventContext> getConfigurationStart() { return configurationStart; }
        @Override public Event<ServerPlayerConnectionEventContext> getPlayerServerJoin() { return playerServerJoin; }
        @Override public Event<ServerPlayerConnectionEventContext> getPlayerServerLeave() { return playerServerLeave; }
        @Override public Event<ServerPlayerRespawnEventContext> getPlayerServerAfterRespawn() { return playerServerAfterRespawn; }
        @Override public Event<ServerPlayerBlockBreakEventContext> getPlayerBlockBreakBefore() { return playerBlockBreakBefore; }
        @Override public Event<ServerPlayerBlockBreakEventContext> getPlayerBlockBreakAfter() { return playerBlockBreakAfter; }
        @Override public Event<ServerPlayerBlockBreakEventContext> getPlayerBlockBreakCanceled() { return playerBlockBreakCanceled; }
    }

    private static final class FakeCoreClientPlatform implements CoreClientPlatform {
        final Event<ClientCommandRegistrationContext> clientCommandRegistration = EventKt.event();
        int entityRendererCalls = 0;

        @Override
        public Event<ClientCommandRegistrationContext> getClientCommandRegistration() {
            return clientCommandRegistration;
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
