package dev.pandasystems.pandalib.core.fabric.mod

import dev.pandasystems.pandalib.core.mod.ModConfigScreenPlatform
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreenFactory
import dev.pandasystems.pandalib.core.modId
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.screens.Screen
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

internal class FabricModConfigScreenPlatform(
	private val loader: FabricLoader = FabricLoader.getInstance(),
) : ModConfigScreenPlatform {
	private val logger = LoggerFactory.getLogger(modId)
	private val registeredFactories = ConcurrentHashMap<String, ModConfigScreenFactory>()
	private val modMenuFactories: Map<String, ModConfigScreenFactory> by lazy { discoverModMenuFactories() }

	override fun register(modId: String, factory: ModConfigScreenFactory) {
		registeredFactories[modId] = factory
	}

	override fun hasConfigScreen(modId: String): Boolean =
		registeredFactories.containsKey(modId) || modMenuFactories.containsKey(modId)

	override fun createConfigScreen(modId: String, parent: Screen?): Screen? {
		val factory = registeredFactories[modId] ?: modMenuFactories[modId] ?: return null
		return factory.create(parent)
	}

	override fun getRegisteredModIds(): Set<String> =
		LinkedHashSet<String>().apply {
			addAll(registeredFactories.keys)
			addAll(modMenuFactories.keys)
		}

	private fun discoverModMenuFactories(): Map<String, ModConfigScreenFactory> {
		if (!loader.isModLoaded("modmenu")) return emptyMap()
		val discovered = LinkedHashMap<String, ModConfigScreenFactory>()

		val containers = try {
			loader.getEntrypointContainers("modmenu", Any::class.java)
		} catch (t: Throwable) {
			logger.warn("Failed to query Fabric 'modmenu' entrypoints for config screen discovery", t)
			return emptyMap()
		}

		for (container in containers) {
			val providerModId = container.provider.metadata.id
			val entrypoint = try {
				container.entrypoint
			} catch (t: Throwable) {
				logger.warn("Failed to instantiate 'modmenu' entrypoint from mod '{}'", providerModId, t)
				continue
			}

			val entrypointClass = entrypoint.javaClass

			try {
				val modFactoryMethod = entrypointClass.getMethod("getModConfigScreenFactory")
				if (modFactoryMethod.declaringClass.name != MOD_MENU_API_CLASS) {
					val factoryObj = modFactoryMethod.invoke(entrypoint)
					wrapModMenuFactory(factoryObj)?.let { factory ->
						discovered.putIfAbsent(providerModId, factory)
					}
				}
			} catch (_: NoSuchMethodException) {
				// Entrypoint does not implement ModMenuApi
			} catch (t: Throwable) {
				logger.warn("Failed to read getModConfigScreenFactory() from mod '{}'", providerModId, t)
			}

			try {
				val providedMethod = entrypointClass.getMethod("getProvidedConfigScreenFactories")
				val provided = providedMethod.invoke(entrypoint) as? Map<*, *>
				if (provided != null) {
					for ((key, value) in provided) {
						val targetModId = key as? String ?: continue
						wrapModMenuFactory(value)?.let { factory ->
							discovered.putIfAbsent(targetModId, factory)
						}
					}
				}
			} catch (_: NoSuchMethodException) {
				// Entrypoint does not implement ModMenuApi
			} catch (t: Throwable) {
				logger.warn("Failed to read getProvidedConfigScreenFactories() from mod '{}'", providerModId, t)
			}
		}

		return discovered
	}

	private fun wrapModMenuFactory(factoryObj: Any?): ModConfigScreenFactory? {
		if (factoryObj == null) return null
		val createMethod = try {
			factoryObj.javaClass.getMethod("create", Screen::class.java)
		} catch (_: NoSuchMethodException) {
			return null
		}
		createMethod.isAccessible = true
		return ModConfigScreenFactory { parent ->
			try {
				createMethod.invoke(factoryObj, parent) as? Screen
			} catch (t: Throwable) {
				logger.warn("Failed to create Mod Menu config screen via {}", factoryObj.javaClass.name, t)
				null
			}
		}
	}

	private companion object {
		const val MOD_MENU_API_CLASS = "com.terraformersmc.modmenu.api.ModMenuApi"
	}
}
