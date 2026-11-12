package dev.pandasystems.pandalib.core.platform

object MinecraftRuntime {
    @JvmStatic
    val type: RuntimeType
        get() = CorePlatforms.common.runtime.type

    @JvmStatic
    val environment: RuntimeEnvironment
        get() = CorePlatforms.common.runtime.environment

    @JvmStatic
    val isDevelopmentEnvironment: Boolean
        get() = CorePlatforms.common.runtime.isDevelopmentEnvironment

    @JvmStatic
    val isClient: Boolean
        get() = environment == RuntimeEnvironment.CLIENT

    @JvmStatic
    val isServer: Boolean
        get() = environment == RuntimeEnvironment.SERVER

    @JvmStatic
    val isFabric: Boolean
        get() = type == RuntimeType.FABRIC

    @JvmStatic
    val isNeoForge: Boolean
        get() = type == RuntimeType.NEO_FORGE
}

enum class RuntimeType {
    FABRIC,
    NEO_FORGE,
}

enum class RuntimeEnvironment {
    CLIENT,
    SERVER,
}
