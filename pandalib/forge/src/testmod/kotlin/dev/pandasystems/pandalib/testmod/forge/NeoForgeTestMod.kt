package dev.pandasystems.pandalib.testmod.forge

import dev.pandasystems.pandalib.testmod.CommonClientTestMod
import dev.pandasystems.pandalib.testmod.CommonTestMod
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.loading.FMLEnvironment

@Mod("pandalib_test")
class NeoForgeTestMod {
    init {
        CommonTestMod.init()
        if (FMLEnvironment.dist == Dist.CLIENT) {
            CommonClientTestMod.initClient()
        }
    }
}