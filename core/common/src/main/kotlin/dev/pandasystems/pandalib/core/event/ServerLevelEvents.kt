package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.world.level.LevelAccessor

data class ServerLevelEventContext(val level: LevelAccessor)

object ServerLevelEvents {
    @JvmStatic
    val levelLoad: Event<ServerLevelEventContext>
        get() = CorePlatforms.common.levelLoad

    @JvmStatic
    val levelUnload: Event<ServerLevelEventContext>
        get() = CorePlatforms.common.levelUnload
}
