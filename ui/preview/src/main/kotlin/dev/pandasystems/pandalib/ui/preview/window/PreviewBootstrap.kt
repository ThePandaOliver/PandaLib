package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.dev.UiDevApi
import net.minecraft.core.registries.BuiltInRegistries

/** Sets up what the game normally has ready before any UI exists. Each part is optional: a failure only costs a feature. */
internal object PreviewBootstrap {
	fun prepare() {
		UiDevApi.useWithoutGame(PreviewFont)
		runCatching {
			net.minecraft.SharedConstants.tryDetectVersion()
			net.minecraft.server.Bootstrap.bootStrap()
			// Items only get their default components once these are applied; without them `ItemStack(Items.X)` fails.
			val lookup = net.minecraft.data.registries.VanillaRegistries.createLookup()
			BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach { it.apply() }
		}.onFailure { println("Minecraft's registries could not be set up (${it.message}); items will not show.") }
	}
}
