package dev.pandasystems.pandalib.core.platform

import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import dev.pandasystems.pandalib.core.registry.DeferredObject
import dev.pandasystems.pandalib.core.registry.DeferredRegistry
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import java.nio.file.Path
import java.util.function.Supplier

interface CorePlatform {
    val runtime: RuntimeInfo
    val paths: PathsInfo

    fun <T : Any> createRegistry(registryKey: ResourceKey<out Registry<T>>): DeferredRegistry<T>

    val commandRegistration: Event<CommandRegistrationContext>

    val serverTickPre: Event<ServerTickEventContext>
    val serverTickPost: Event<ServerTickEventContext>

    val serverStarting: Event<ServerLifecycleEventContext>
    val serverStarted: Event<ServerLifecycleEventContext>
    val serverStopping: Event<ServerLifecycleEventContext>
    val serverStopped: Event<ServerLifecycleEventContext>

    val levelLoad: Event<ServerLevelEventContext>
    val levelUnload: Event<ServerLevelEventContext>

    val configurationStart: Event<ServerConfigurationConnectionEventContext>

    val playerServerJoin: Event<ServerPlayerConnectionEventContext>
    val playerServerLeave: Event<ServerPlayerConnectionEventContext>
    val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext>
    val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext>
    val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext>
    val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext>

    data class RuntimeInfo(
        val type: RuntimeType,
        val environment: RuntimeEnvironment,
        val isDevelopmentEnvironment: Boolean,
    )

    data class PathsInfo(
        val gamePath: Path,
        val configPath: Path,
        val modsPath: Path,
    )
}

interface CoreClientPlatform {
    val clientCommandRegistration: Event<ClientCommandRegistrationContext>

    fun <T : Entity> registerEntityRenderer(
        type: Supplier<out EntityType<out T>>,
        provider: EntityRendererProvider<T>,
    )

    fun <T : Entity> registerEntityRenderer(
        type: DeferredObject<EntityType<out T>>,
        provider: EntityRendererProvider<T>,
    ) {
        type.onBind { registerEntityRenderer(Supplier { it }, provider) }
    }

    fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
        type: Supplier<out BlockEntityType<out T>>,
        provider: BlockEntityRendererProvider<T, S>,
    )

    fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
        type: DeferredObject<BlockEntityType<out T>>,
        provider: BlockEntityRendererProvider<T, S>,
    ) {
        type.onBind { registerBlockEntityRenderer(Supplier { it }, provider) }
    }
}

internal object CorePlatforms {
    val common: CorePlatform by platformService()
    val client: CoreClientPlatform by platformService()
}
