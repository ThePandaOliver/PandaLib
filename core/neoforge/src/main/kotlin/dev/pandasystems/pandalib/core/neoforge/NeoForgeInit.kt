package dev.pandasystems.pandalib.core.neoforge

import dev.pandasystems.pandalib.core.PandaLibMain
import dev.pandasystems.pandalib.core.neoforge.event.CreativeTabEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.EntityAttributeEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ItemComponentEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.platform.NeoForgeCorePlatform
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod

@Mod("pandalib_core")
internal class NeoForgeInit(
	eventBus: IEventBus
) {
	init {
		Companion.eventBus = eventBus
		PandaLibMain()

		eventBus.addListener(NeoForgeCorePlatform::onRegisterEvent)
		eventBus.addListener(ModLifecycleEventsImpl::onCommonSetup)
		eventBus.addListener(CreativeTabEventsImpl::onBuildCreativeModeTabContents)
		eventBus.addListener(ItemComponentEventsImpl::onModifyDefaultComponents)
		eventBus.addListener(EntityAttributeEventsImpl::onEntityAttributeCreation)
	}

	companion object {
		lateinit var eventBus: IEventBus
			private set
	}
}

