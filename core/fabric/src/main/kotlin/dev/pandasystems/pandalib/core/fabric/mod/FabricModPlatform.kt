package dev.pandasystems.pandalib.core.fabric.mod

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.mod.ModDependency
import dev.pandasystems.pandalib.core.mod.ModDependencyKind
import dev.pandasystems.pandalib.core.mod.ModEnvironment
import dev.pandasystems.pandalib.core.mod.ModImage
import dev.pandasystems.pandalib.core.mod.ModInfo
import dev.pandasystems.pandalib.core.mod.ModLinks
import dev.pandasystems.pandalib.core.mod.ModLinksBuilder
import dev.pandasystems.pandalib.core.mod.ModPerson
import dev.pandasystems.pandalib.core.mod.ModPlatform
import dev.pandasystems.pandalib.core.mod.client.ClientModResources
import dev.pandasystems.pandalib.core.platform.MinecraftRuntime
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.loader.api.ModContainer
import net.fabricmc.loader.api.metadata.CustomValue
import net.fabricmc.loader.api.metadata.ModDependency as FabricModDependency
import net.fabricmc.loader.api.metadata.ModEnvironment as FabricModEnvironment
import net.fabricmc.loader.api.metadata.Person
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path

internal class FabricModPlatform(
	private val loader: FabricLoader = FabricLoader.getInstance(),
) : ModPlatform {
	private val modsById: Map<String, ModInfo> by lazy {
		val map = LinkedHashMap<String, ModInfo>()
		for (container in loader.allMods) {
			val info = FabricModInfo(container)
			map[info.id] = info
		}
		map
	}

	override val mods: Collection<ModInfo>
		get() = modsById.values

	override fun getMod(modId: String): ModInfo? {
		modsById[modId]?.let { return it }
		val resolved = loader.getModContainer(modId).orElse(null) ?: return null
		return modsById[resolved.metadata.id] ?: FabricModInfo(resolved)
	}

	override fun isLoaded(modId: String): Boolean = loader.isModLoaded(modId)
}

private class FabricModInfo(
	private val container: ModContainer,
) : ModInfo {
	private val metadata = container.metadata

	override val id: String = metadata.id

	override val displayName: String = metadata.name.ifBlank { metadata.id }

	override val version: String = metadata.version.friendlyString

	override val description: String = metadata.description.replace("\r\n", "\n")

	override val authors: List<ModPerson> by lazy {
		metadata.authors.map { it.toModPerson() }
	}

	override val contributors: List<ModPerson> by lazy {
		metadata.contributors.map { it.toModPerson() }
	}

	override val credits: String? by lazy {
		readCustomString("pandalib", "credits")
			?: readCustomString("credits")
	}

	override val licenses: List<String> by lazy {
		metadata.license.filter { it.isNotBlank() }
	}

	override val environment: ModEnvironment = when (metadata.environment) {
		FabricModEnvironment.CLIENT -> ModEnvironment.CLIENT
		FabricModEnvironment.SERVER -> ModEnvironment.SERVER
		FabricModEnvironment.UNIVERSAL -> ModEnvironment.BOTH
	}

	override val links: ModLinks by lazy {
		val builder = ModLinksBuilder()
		builder.putAll(metadata.contact.asMap())
		readCustomStringMap("modmenu", "links").forEach { (key, value) ->
			builder.put(key, value)
		}
		readCustomStringMap("pandalib", "links").forEach { (key, value) ->
			builder.put(key, value)
		}
		builder.build()
	}

	private val iconBlur: Boolean by lazy {
		readCustomBoolean("pandalib", "iconBlur")
			?: readCustomBoolean("iconBlur")
			?: false
	}

	private val bannerBlur: Boolean by lazy {
		readCustomBoolean("pandalib", "bannerBlur")
			?: readCustomBoolean("bannerBlur")
			?: false
	}

	override val icon: ModImage? by lazy {
		getIcon(128)
	}

	override fun getIcon(preferredSize: Int): ModImage? {
		val iconPath = metadata.getIconPath(preferredSize).orElse(null)
			?.trim()
			?.takeIf { it.isNotEmpty() }
			?: return null
		return FabricModImage(container, iconPath, iconBlur)
	}

	override val banner: ModImage? by lazy {
		val bannerPath = readCustomString("pandalib", "banner")
			?: readCustomString("banner")
			?: readCustomString("modmenu", "banner")
			?: if (id == "minecraft") "minecraft:textures/gui/title/minecraft.png" else null
		bannerPath?.let { FabricModImage(container, it, bannerBlur) }
	}

	override val provides: Set<String> by lazy {
		metadata.provides.toSet()
	}

	override val dependencies: List<ModDependency> by lazy {
		metadata.dependencies.map { dep ->
			ModDependency(
				modId = dep.modId,
				kind = when (dep.kind) {
					FabricModDependency.Kind.DEPENDS -> ModDependencyKind.REQUIRED
					FabricModDependency.Kind.RECOMMENDS -> ModDependencyKind.RECOMMENDED
					FabricModDependency.Kind.SUGGESTS -> ModDependencyKind.OPTIONAL
					FabricModDependency.Kind.CONFLICTS -> ModDependencyKind.DISCOURAGED
					FabricModDependency.Kind.BREAKS -> ModDependencyKind.INCOMPATIBLE
				},
				versionRange = dep.versionRequirements
					.joinToString(" || ") { it.toString() }
					.ifBlank { null },
				side = ModEnvironment.BOTH,
			)
		}
	}

	override val parentModId: String? by lazy {
		container.containingMod.map { it.metadata.id }.orElse(null)
	}

	override val nestedModIds: Set<String> by lazy {
		container.containedMods.mapTo(LinkedHashSet()) { it.metadata.id }
	}

	override val isBuiltin: Boolean = metadata.type == "builtin"

	override val rootPaths: List<Path> by lazy {
		container.rootPaths.toList()
	}

	override val customProperties: Map<String, Any?> by lazy {
		metadata.customValues.mapValues { (_, value) -> value.toKotlinValue() }
	}

	override fun findPath(path: String): Path? {
		val normalized = path.removePrefix("/")
		if (normalized.isEmpty()) return null
		return container.findPath(normalized).orElse(null)
	}

	override fun openResource(path: String): InputStream? {
		val resolved = findPath(path) ?: return null
		if (!Files.isRegularFile(resolved)) return null
		return try {
			Files.newInputStream(resolved)
		} catch (_: IOException) {
			null
		}
	}

	private fun readCustomValue(vararg keys: String): CustomValue? {
		if (keys.isEmpty()) return null
		var current: CustomValue? = metadata.getCustomValue(keys[0])
		for (i in 1 until keys.size) {
			val obj = current?.takeIf { it.type == CustomValue.CvType.OBJECT }?.asObject ?: return null
			current = obj.get(keys[i])
		}
		return current
	}

	private fun readCustomString(vararg keys: String): String? {
		val value = readCustomValue(*keys) ?: return null
		if (value.type != CustomValue.CvType.STRING) return null
		return value.asString.trim().takeIf { it.isNotEmpty() }
	}

	private fun readCustomBoolean(vararg keys: String): Boolean? {
		val value = readCustomValue(*keys) ?: return null
		if (value.type != CustomValue.CvType.BOOLEAN) return null
		return value.asBoolean
	}

	private fun readCustomStringMap(vararg keys: String): Map<String, String> {
		val value = readCustomValue(*keys) ?: return emptyMap()
		if (value.type != CustomValue.CvType.OBJECT) return emptyMap()
		val result = LinkedHashMap<String, String>()
		for ((entryKey, entryValue) in value.asObject) {
			if (entryValue.type == CustomValue.CvType.STRING) {
				val clean = entryValue.asString.trim()
				if (clean.isNotEmpty()) {
					result[entryKey] = clean
				}
			}
		}
		return result
	}

	private fun Person.toModPerson(): ModPerson =
		ModPerson(name = name, contact = contact.asMap().toMap())

	private fun CustomValue.toKotlinValue(): Any? = when (type) {
		CustomValue.CvType.OBJECT -> {
			val map = LinkedHashMap<String, Any?>()
			for ((k, v) in asObject) {
				map[k] = v.toKotlinValue()
			}
			map
		}
		CustomValue.CvType.ARRAY -> asArray.map { it.toKotlinValue() }
		CustomValue.CvType.STRING -> asString
		CustomValue.CvType.NUMBER -> asNumber
		CustomValue.CvType.BOOLEAN -> asBoolean
		CustomValue.CvType.NULL -> null
	}

	override fun toString(): String = "FabricModInfo(id='$id', version='$version')"
}

private class FabricModImage(
	private val container: ModContainer,
	override val path: String,
	override val blur: Boolean,
) : ModImage {
	override fun openStream(): InputStream? {
		val poundIndex = path.indexOf('#')
		if (poundIndex > 0) {
			if (MinecraftRuntime.isClient) {
				val packId = path.substring(0, poundIndex)
				val entryPath = path.substring(poundIndex + 1)
				return ClientModResources.openPackRoot(packId, entryPath)
			}
			return null
		}

		if (path.indexOf(':') > 0) {
			val id = Identifier.tryParse(path) ?: return null
			if (MinecraftRuntime.isClient) {
				ClientModResources.openPackAsset(id)?.let { return it }
			}
			return openFromContainer("assets/${id.namespace}/${id.path}")
		}

		openFromContainer(path)?.let { return it }

		val normalized = path.removePrefix("/")
		if (MinecraftRuntime.isClient && normalized.startsWith("assets/")) {
			val rest = normalized.removePrefix("assets/")
			val slashIndex = rest.indexOf('/')
			if (slashIndex > 0 && slashIndex < rest.length - 1) {
				val id = Identifier.tryBuild(rest.substring(0, slashIndex), rest.substring(slashIndex + 1))
				if (id != null) {
					return ClientModResources.openPackAsset(id)
				}
			}
		}

		return null
	}

	private fun openFromContainer(relativePath: String): InputStream? {
		val normalized = relativePath.removePrefix("/")
		if (normalized.isEmpty()) return null
		val resolved = container.findPath(normalized).orElse(null) ?: return null
		if (!Files.isRegularFile(resolved)) return null
		return try {
			Files.newInputStream(resolved)
		} catch (_: IOException) {
			null
		}
	}

	override fun toString(): String = "FabricModImage(modId='${container.metadata.id}', path='$path', blur=$blur)"
}
