package dev.pandasystems.pandalib.core.platform

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerJoinEventContext
import dev.pandasystems.pandalib.core.event.client.ClientPlayerLeaveEventContext
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext
import dev.pandasystems.pandalib.core.event.client.ItemTooltipEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterKeyMappingsEventContext
import dev.pandasystems.pandalib.core.event.client.RegisterMenuScreensEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCharTypedEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenCloseEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenInitEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenKeyEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseButtonEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenMouseScrollEventContext
import dev.pandasystems.pandalib.core.event.client.ScreenRenderEventContext

interface ClientEventPlatform {
	val clientSetup: Event<ModSetupEventContext>

	val registerClientReloadListeners: Event<RegisterClientReloadListenersEventContext>
	val registerHudLayers: Event<RegisterHudLayersEventContext>
	val registerKeyMappings: Event<RegisterKeyMappingsEventContext>
	val registerMenuScreens: Event<RegisterMenuScreensEventContext>

	val itemTooltip: Event<ItemTooltipEventContext>

	val screenBeforeInit: Event<ScreenInitEventContext>
	val screenAfterInit: Event<ScreenInitEventContext>
	val screenBeforeRender: Event<ScreenRenderEventContext>
	val screenAfterRender: Event<ScreenRenderEventContext>
	val screenClose: Event<ScreenCloseEventContext>
	val screenKeyPressed: Event<ScreenKeyEventContext>
	val screenKeyReleased: Event<ScreenKeyEventContext>
	val screenCharTyped: Event<ScreenCharTypedEventContext>
	val screenMouseClicked: Event<ScreenMouseButtonEventContext>
	val screenMouseReleased: Event<ScreenMouseButtonEventContext>
	val screenMouseScrolled: Event<ScreenMouseScrollEventContext>

	val clientStarted: Event<ClientLifecycleEventContext>
	val clientStopping: Event<ClientLifecycleEventContext>

	val clientTickPre: Event<ClientTickEventContext>
	val clientTickPost: Event<ClientTickEventContext>
	val clientLevelTickPre: Event<ClientLevelTickEventContext>
	val clientLevelTickPost: Event<ClientLevelTickEventContext>

	val clientLevelLoad: Event<ClientLevelEventContext>

	val clientPlayerJoin: Event<ClientPlayerJoinEventContext>
	val clientPlayerLeave: Event<ClientPlayerLeaveEventContext>
}
