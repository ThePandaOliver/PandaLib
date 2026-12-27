package dev.pandasystems.pandalib.networking;

import dev.pandasystems.pandalib.core.platform.Services;
import dev.pandasystems.pandalib.networking.client.ClientConfigurationNetworkManager;
import dev.pandasystems.pandalib.networking.client.ClientConfigurationPacketHandler;
import dev.pandasystems.pandalib.networking.client.ClientPlayNetworkManager;
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler;
import dev.pandasystems.pandalib.networking.codec.PacketCodec;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.junit.After;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

public class NetworkingJavaInteropTest {

    @After
    public void cleanupOverrides() {
        Services.clearOverride(NetworkingPlatform.class);
        Services.clearOverride(NetworkingClientPlatform.class);
    }

    @Test
    public void javaConsumersCanUseNetworkingFacadesCleanly() {
        FakeNetworkingPlatform common = new FakeNetworkingPlatform();
        FakeNetworkingClientPlatform client = new FakeNetworkingClientPlatform();
        Services.registerOverride(NetworkingPlatform.class, common);
        Services.registerOverride(NetworkingClientPlatform.class, client);

        PacketCodec<String> codec = new PacketCodec<>() {
            @Override
            public byte[] encode(String value) {
                return value.getBytes();
            }

            @Override
            public String decode(byte[] data) {
                return new String(data);
            }
        };

        PacketType<String> playC2S = new PacketType<>(
            ResourceLocation.fromNamespaceAndPath("javatest", "play_c2s"),
            PacketDirection.CLIENT_TO_SERVER,
            codec,
            NetworkPhase.PLAY
        );
        PacketType<String> configS2C = new PacketType<>(
            ResourceLocation.fromNamespaceAndPath("javatest", "config_s2c"),
            PacketDirection.SERVER_TO_CLIENT,
            codec,
            NetworkPhase.CONFIGURATION
        );

        PlayNetworkManager.register(playC2S, (ctx, packet) -> ctx.getExecutor().execute(() -> { }));
        PlayNetworkManager.broadcast(playC2S, "hello");
        PlayNetworkManager.broadcast(playC2S, "filtered", player -> true);
        assertEquals(1, common.playReceivers.get());
        assertEquals(2, common.broadcasts.get());

        ConfigurationNetworkManager.registerPayload(configS2C);
        ClientConfigurationNetworkManager.register(configS2C, (ctx, packet) -> { });
        ClientPlayNetworkManager.sendToServer(playC2S, "ping");
        assertEquals(1, common.configPayloads.get());
        assertEquals(1, client.configReceivers.get());
        assertEquals(1, client.playSentToServer.get());
    }

    private static final class FakeNetworkingPlatform implements NetworkingPlatform {
        final AtomicInteger playReceivers = new AtomicInteger();
        final AtomicInteger broadcasts = new AtomicInteger();
        final AtomicInteger configPayloads = new AtomicInteger();

        @Override public <T> void registerPlayPayload(PacketType<T> type) { }
        @Override public <T> void registerPlayReceiver(PacketType<T> type, PlayPacketHandler<T> handler) { playReceivers.incrementAndGet(); }
        @Override public <T> void sendToPlayer(Player player, PacketType<T> type, T value) { }
        @Override public <T> void broadcast(PacketType<T> type, T value, PlayerFilter filter) { broadcasts.incrementAndGet(); }
        @Override public <T> void registerConfigurationPayload(PacketType<T> type) { configPayloads.incrementAndGet(); }
        @Override public <T> void registerConfigurationReceiver(PacketType<T> type, ConfigurationPacketHandler<T> handler) { }
        @Override public <T> void sendToClient(ServerConfigurationPacketListener listener, PacketType<T> type, T value) { }
    }

    private static final class FakeNetworkingClientPlatform implements NetworkingClientPlatform {
        final AtomicInteger configReceivers = new AtomicInteger();
        final AtomicInteger playSentToServer = new AtomicInteger();

        @Override public <T> void registerPlayReceiver(PacketType<T> type, ClientPlayPacketHandler<T> handler) { }
        @Override public <T> void sendPlayToServer(PacketType<T> type, T value) { playSentToServer.incrementAndGet(); }
        @Override public <T> void registerConfigurationReceiver(PacketType<T> type, ClientConfigurationPacketHandler<T> handler) { configReceivers.incrementAndGet(); }
        @Override public <T> void sendConfigurationToServer(PacketType<T> type, T value) { }
    }
}
