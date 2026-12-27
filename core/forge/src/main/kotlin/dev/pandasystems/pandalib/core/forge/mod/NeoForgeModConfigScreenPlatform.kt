package dev.pandasystems.pandalib.core.forge.mod

import dev.pandasystems.pandalib.core.mod.ModConfigScreenPlatform
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreenFactory
import dev.pandasystems.pandalib.core.modId
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraftforge.client.ConfigScreenHandler
import net.minecraftforge.fml.ModList
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

internal class NeoForgeModConfigScreenPlatform : ModConfigScreenPlatform {
	private val logger = LoggerFactory.getLogger(modId)
	private val registeredFactories = ConcurrentHashMap<String, ModConfigScreenFactory>()

	override fun register(modId: String, factory: ModConfigScreenFactory) {
		registeredFactories[modId] = factory

		val modList = ModList.get()
		if (modList == null) {
			logger.warn("Registered config screen for mod '{}' before ModList was initialized", modId)
			return
		}

		val container = modList.getModContainerById(modId).orElse(null)
		if (container == null) {
			logger.warn("Registered config screen for unknown Forge mod '{}'", modId)
			return
		}

		container.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory::class.java) {
			ConfigScreenHandler.ConfigScreenFactory { _, parent -> factory.create(parent) ?: parent }
		}
	}

	override fun hasConfigScreen(modId: String): Boolean {
		if (registeredFactories.containsKey(modId)) return true
		val container = ModList.get()?.getModContainerById(modId)?.orElse(null) ?: return false
		return container.getCustomExtension(ConfigScreenHandler.ConfigScreenFactory::class.java).isPresent
	}

	override fun createConfigScreen(modId: String, parent: Screen?): Screen? {
		registeredFactories[modId]?.let { factory ->
			return factory.create(parent)
		}
		val container = ModList.get()?.getModContainerById(modId)?.orElse(null) ?: return null
		val extension = container.getCustomExtension(ConfigScreenHandler.ConfigScreenFactory::class.java).orElse(null) ?: return null
		val resolvedParent = parent ?: Minecraft.getInstance().screen ?: return null
		return extension.screenFunction().apply(Minecraft.getInstance(), resolvedParent)
	}

	override fun getRegisteredModIds(): Set<String> {
		val result = LinkedHashSet<String>()
		result.addAll(registeredFactories.keys)
		val modList = ModList.get() ?: return result
		for (modInfo in modList.mods) {
			val container = modList.getModContainerById(modInfo.modId).orElse(null) ?: continue
			if (container.getCustomExtension(ConfigScreenHandler.ConfigScreenFactory::class.java).isPresent) {
				result.add(modInfo.modId)
			}
		}
		return result
	}
}
