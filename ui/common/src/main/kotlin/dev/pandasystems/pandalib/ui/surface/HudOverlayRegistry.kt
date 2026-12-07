package dev.pandasystems.pandalib.ui.surface

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.core.platform.platformService
import dev.pandasystems.pandalib.ui.dsl.UiScope
import net.minecraft.resources.Identifier

enum class VanillaHudLayer {
	CROSSHAIR,
	HOTBAR,
	HEALTH,
	ARMOR,
	FOOD,
	AIR,
	EXPERIENCE_LEVEL,
	EFFECTS,
	BOSS_BAR,
	SCOREBOARD,
	CHAT,
	PLAYER_LIST,
	SUBTITLES
}

sealed interface HudAnchor {
	data object First : HudAnchor
	data object Last : HudAnchor
	data class Before(val layer: VanillaHudLayer) : HudAnchor
	data class After(val layer: VanillaHudLayer) : HudAnchor
}

/**
 * Client-only platform SPI implemented once per loader module (`ui/fabric`, `ui/neoforge`).
 * Consumers should use [HudOverlayRegistry].
 */
interface UiClientPlatform {
	fun registerHud(
		id: Identifier,
		anchor: HudAnchor,
		content: @Composable UiScope.() -> Unit,
	)
}

internal object UiPlatforms {
	val client: UiClientPlatform by platformService()
}

object HudOverlayRegistry {
	fun register(
		id: Identifier,
		anchor: HudAnchor = HudAnchor.Last,
		content: @Composable UiScope.() -> Unit,
	) {
		UiPlatforms.client.registerHud(id, anchor, content)
	}
}
