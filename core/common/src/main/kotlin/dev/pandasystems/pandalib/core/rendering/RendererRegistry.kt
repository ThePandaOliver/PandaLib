package dev.pandasystems.pandalib.core.rendering

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import dev.pandasystems.pandalib.core.registry.DeferredObject
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import java.util.function.Supplier

object RendererRegistry {
    @JvmStatic
    fun <T : Entity> registerEntityRenderer(
        type: Supplier<out EntityType<out T>>,
        provider: EntityRendererProvider<T>,
    ) {
        if (type is DeferredObject<*>) {
            @Suppress("UNCHECKED_CAST")
            CorePlatforms.client.registerEntityRenderer(type as DeferredObject<EntityType<out T>>, provider)
        } else {
            CorePlatforms.client.registerEntityRenderer(type, provider)
        }
    }

    @JvmSynthetic
    fun <T : Entity> registerEntityRenderer(
        type: () -> EntityType<out T>,
        provider: EntityRendererProvider<T>,
    ) = CorePlatforms.client.registerEntityRenderer(Supplier(type), provider)

    @JvmStatic
    fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
        type: Supplier<out BlockEntityType<out T>>,
        provider: BlockEntityRendererProvider<T, S>,
    ) {
        if (type is DeferredObject<*>) {
            @Suppress("UNCHECKED_CAST")
            CorePlatforms.client.registerBlockEntityRenderer(type as DeferredObject<BlockEntityType<out T>>, provider)
        } else {
            CorePlatforms.client.registerBlockEntityRenderer(type, provider)
        }
    }

    @JvmSynthetic
    fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
        type: () -> BlockEntityType<out T>,
        provider: BlockEntityRendererProvider<T, S>,
    ) = CorePlatforms.client.registerBlockEntityRenderer(Supplier(type), provider)
}
