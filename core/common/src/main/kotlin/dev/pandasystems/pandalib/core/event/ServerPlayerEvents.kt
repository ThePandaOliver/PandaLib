package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState

data class ServerPlayerConnectionEventContext(val player: Player)

sealed interface ServerPlayerRespawnEventContext {
    val player: Player

    val fabric: ServerPlayerRespawnEventContextFabric?
        get() = this as? ServerPlayerRespawnEventContextFabric
    val forge: ServerPlayerRespawnEventContextForge?
        get() = this as? ServerPlayerRespawnEventContextForge
}

data class ServerPlayerRespawnEventContextFabric(
    override val player: Player,
    val oldPlayer: Player,
    val alive: Boolean,
) : ServerPlayerRespawnEventContext

data class ServerPlayerRespawnEventContextForge(
    override val player: Player,
) : ServerPlayerRespawnEventContext

data class ServerPlayerBlockBreakEventContext(
    val level: LevelAccessor,
    val player: Player,
    val pos: BlockPos,
    val blockState: BlockState,
    val blockEntity: BlockEntity?,
    var isCanceled: Boolean = false,
)

object ServerPlayerEvents {
    @JvmStatic
    val playerServerJoin: Event<ServerPlayerConnectionEventContext>
        get() = CorePlatforms.common.playerServerJoin

    @JvmStatic
    val playerServerLeave: Event<ServerPlayerConnectionEventContext>
        get() = CorePlatforms.common.playerServerLeave

    @JvmStatic
    val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext>
        get() = CorePlatforms.common.playerServerAfterRespawn

    @JvmStatic
    val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext>
        get() = CorePlatforms.common.playerBlockBreakBefore

    @JvmStatic
    val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext>
        get() = CorePlatforms.common.playerBlockBreakAfter

    @JvmStatic
    val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext>
        get() = CorePlatforms.common.playerBlockBreakCanceled

    @JvmStatic
    fun dispatchBlockBreakBefore(
        level: LevelAccessor,
        player: Player,
        pos: BlockPos,
        blockState: BlockState,
        blockEntity: BlockEntity?,
    ): Boolean = playerBlockBreakBefore.invoke(
        ServerPlayerBlockBreakEventContext(level, player, pos, blockState, blockEntity, false)
    ).isCanceled

    @JvmStatic
    fun dispatchBlockBreakAfter(
        level: LevelAccessor,
        player: Player,
        pos: BlockPos,
        blockState: BlockState,
        blockEntity: BlockEntity?,
    ) {
        playerBlockBreakAfter.invoke(
            ServerPlayerBlockBreakEventContext(level, player, pos, blockState, blockEntity, false)
        )
    }

    @JvmStatic
    fun dispatchBlockBreakCanceled(
        level: LevelAccessor,
        player: Player,
        pos: BlockPos,
        blockState: BlockState,
        blockEntity: BlockEntity?,
    ) {
        playerBlockBreakCanceled.invoke(
            ServerPlayerBlockBreakEventContext(level, player, pos, blockState, blockEntity, false)
        )
    }
}
