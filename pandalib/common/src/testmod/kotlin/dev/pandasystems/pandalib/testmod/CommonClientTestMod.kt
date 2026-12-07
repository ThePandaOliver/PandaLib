package dev.pandasystems.pandalib.testmod

import dev.pandasystems.pandalib.core.command.ClientCommandRegistry
import dev.pandasystems.pandalib.ui.surface.HudAnchor
import dev.pandasystems.pandalib.ui.surface.HudOverlayRegistry
import dev.pandasystems.pandalib.ui.surface.VanillaHudLayer
import dev.pandasystems.pandalib.core.handles.id
import dev.pandasystems.pandalib.testmod.UiShowcaseHooks
import dev.pandasystems.pandalib.testmod.networking.ClientNetworkTestManager
import dev.pandasystems.pandalib.testmod.ui.UiShowcaseHudOverlay
import dev.pandasystems.pandalib.testmod.ui.UiShowcaseState
import dev.pandasystems.pandalib.testmod.ui.createUiShowcaseScreen
import net.minecraft.client.Minecraft

object CommonClientTestMod {
	private val showcaseState = UiShowcaseState()

	@Volatile
	private var pendingOpenShowcase = false

	fun initClient() {
		ClientNetworkTestManager.registerClientHandlers()

		UiShowcaseHooks.openShowcase = {
			Minecraft.getInstance().setScreenAndShow(createUiShowcaseScreen(showcaseState))
		}

		ClientCommandRegistry.register {
			register(
				literal("pandaui")
					.executes {
						requestOpenUiShowcase()
						1
					}
			)
		}

		HudOverlayRegistry.register(
			id = id("pandalib_test", "showcase_hud"),
			anchor = HudAnchor.After(VanillaHudLayer.HOTBAR)
		) { UiShowcaseHudOverlay(showcaseState) }
	}

	fun requestOpenUiShowcase() {
		pendingOpenShowcase = true
	}

	fun consumePendingOpenUiShowcase() {
		SelfTest.tick(showcaseState)
		if (pendingOpenShowcase) {
			pendingOpenShowcase = false
			UiShowcaseHooks.openShowcase?.invoke()
		}
	}
}
