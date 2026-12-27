package dev.pandasystems.pandalib.core.forge

import dev.pandasystems.pandalib.core.PandaLibMain
import dev.pandasystems.pandalib.core.forge.event.CreativeTabEventsImpl
import dev.pandasystems.pandalib.core.forge.event.EntityAttributeEventsImpl
import dev.pandasystems.pandalib.core.forge.event.ModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.forge.platform.NeoForgeCorePlatform
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.eventbus.api.IEventBus
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext
import net.minecraftforge.fml.loading.FMLEnvironment

@Mod("pandalib_core")
internal class NeoForgeInit {
	init {
		val modEventBus = FMLJavaModLoadingContext.get().modEventBus
		eventBus = modEventBus
		PandaLibMain()

		modEventBus.addListener(NeoForgeCorePlatform::onRegisterEvent)
		modEventBus.addListener(ModLifecycleEventsImpl::onCommonSetup)
		modEventBus.addListener(CreativeTabEventsImpl::onBuildCreativeModeTabContents)
		modEventBus.addListener(EntityAttributeEventsImpl::onEntityAttributeCreation)

		if (FMLEnvironment.dist == Dist.CLIENT) {
			NeoForgeClientInit.init(modEventBus)
		}
	}

	companion object {
		lateinit var eventBus: IEventBus
			private set
	}
}

