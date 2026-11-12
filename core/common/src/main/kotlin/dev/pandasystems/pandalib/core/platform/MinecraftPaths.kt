package dev.pandasystems.pandalib.core.platform

import java.nio.file.Path

object MinecraftPaths {
    @JvmStatic
    val gamePath: Path
        get() = CorePlatforms.common.paths.gamePath

    @JvmStatic
    val configPath: Path
        get() = CorePlatforms.common.paths.configPath

    @JvmStatic
    val modsPath: Path
        get() = CorePlatforms.common.paths.modsPath
}
