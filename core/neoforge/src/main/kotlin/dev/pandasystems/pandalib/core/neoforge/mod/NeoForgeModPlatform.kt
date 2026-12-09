package dev.pandasystems.pandalib.core.neoforge.mod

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
import net.neoforged.fml.ModList
import net.neoforged.neoforge.resource.ResourcePackLoader
import net.neoforged.neoforgespi.language.IConfigurable
import net.neoforged.neoforgespi.language.IModInfo
import net.neoforged.neoforgespi.locating.IModFile
import java.io.IOException
import java.io.InputStream
import java.nio.file.FileSystemNotFoundException
import java.nio.file.Files
import java.nio.file.Path

internal class NeoForgeModPlatform : ModPlatform {
	@Volatile
	private var cachedMods: Map<String, ModInfo>? = null

	private fun getModsMap(): Map<String, ModInfo> {
		cachedMods?.let { return it }
		val modList = ModList.get() ?: return emptyMap()
		val built = LinkedHashMap<String, ModInfo>()
		for (modInfo in modList.mods) {
			built[modInfo.modId] = NeoForgeModInfo(modInfo)
		}
		cachedMods = built
		return built
	}

	override val mods: Collection<ModInfo>
		get() = getModsMap().values

	override fun getMod(modId: String): ModInfo? = getModsMap()[modId]

	override fun isLoaded(modId: String): Boolean =
		ModList.get()?.isLoaded(modId) ?: getModsMap().containsKey(modId)
}

private class NeoForgeModInfo(
	private val modInfo: IModInfo,
) : ModInfo {
	private val owningFile = modInfo.owningFile
	private val modFile: IModFile? = owningFile?.file

	override val id: String = modInfo.modId

	override val displayName: String = modInfo.displayName.ifBlank { modInfo.modId }

	override val version: String = modInfo.version.toString()

	override val description: String by lazy {
		modInfo.config.getConfigElement<String>("description")
			.map { it.replace("\r\n", "\n") }
			.orElse("")
	}

	override val authors: List<ModPerson> by lazy {
		parsePeople(modInfo.config.getConfigElement<Any>("authors").orElse(null))
	}

	override val contributors: List<ModPerson> by lazy {
		parsePeople(modInfo.config.getConfigElement<Any>("contributors").orElse(null))
	}

	override val credits: String? by lazy {
		modInfo.config.getConfigElement<String>("credits")
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.orElse(null)
	}

	override val licenses: List<String> by lazy {
		val license = owningFile?.license?.trim().orEmpty()
		if (license.isEmpty()) emptyList() else listOf(license)
	}

	override val environment: ModEnvironment by lazy {
		val clientOnly = readConfigBoolean("clientSideOnly") ?: false
		if (clientOnly) ModEnvironment.CLIENT else ModEnvironment.BOTH
	}

	override val links: ModLinks by lazy {
		val builder = ModLinksBuilder()
		builder.homepage(readConfigString("displayURL"))
		builder.homepage(modInfo.modURL.map { it.toString() }.orElse(null))
		builder.issues(readConfigString("issueTrackerURL"))
		builder.updateUrl(modInfo.updateURL.map { it.toString() }.orElse(null))
		builder.licenseUrl(readConfigString("licenseURL"))

		for (key in EXTRA_LINK_KEYS) {
			readConfigString(key)?.let { builder.put(key, it) }
		}

		readConfigStringMap(modInfo.config, "links").forEach { (k, v) -> builder.put(k, v) }
		readConfigStringMap(modInfo.config, "pandalib", "links").forEach { (k, v) -> builder.put(k, v) }
		owningFile?.config?.let { fileConfig ->
			readConfigStringMap(fileConfig, "links").forEach { (k, v) -> builder.put(k, v) }
			readConfigStringMap(fileConfig, "pandalib", "links").forEach { (k, v) -> builder.put(k, v) }
		}

		extractStringMap(modInfo.modProperties["links"]).forEach { (k, v) -> builder.put(k, v) }
		val pandaProps = modInfo.modProperties["pandalib"] as? Map<*, *>
		extractStringMap(pandaProps?.get("links")).forEach { (k, v) -> builder.put(k, v) }

		builder.build()
	}

	override val icon: ModImage? by lazy {
		val iconPath = readConfigString("iconFile")
			?: if (id == "minecraft") "vanilla#pack.png" else null
		val iconBlur = readConfigBoolean("iconBlur") ?: false
		iconPath?.let { NeoForgeModImage(id, modFile, it, iconBlur) }
	}

	override val banner: ModImage? by lazy {
		val explicitBanner = readConfigString("bannerFile")
		if (explicitBanner != null) {
			val blur = readConfigBoolean("bannerBlur") ?: false
			return@lazy NeoForgeModImage(id, modFile, explicitBanner, blur)
		}

		val logoPath = modInfo.logoFile.orElse(null)?.trim()?.takeIf { it.isNotEmpty() }
			?: owningFile?.config?.getConfigElement<String>("logoFile")
				?.map { it.trim() }
				?.filter { it.isNotEmpty() }
				?.orElse(null)
		if (logoPath != null) {
			return@lazy NeoForgeModImage(id, modFile, logoPath, modInfo.logoBlur)
		}

		if (id == "minecraft") {
			NeoForgeModImage(id, modFile, "minecraft:textures/gui/title/minecraft.png", false)
		} else {
			null
		}
	}

	override val provides: Set<String> = emptySet()

	override val dependencies: List<ModDependency> by lazy {
		modInfo.dependencies.map { dep ->
			ModDependency(
				modId = dep.modId,
				kind = when (dep.type) {
					IModInfo.DependencyType.REQUIRED -> ModDependencyKind.REQUIRED
					IModInfo.DependencyType.OPTIONAL -> ModDependencyKind.OPTIONAL
					IModInfo.DependencyType.INCOMPATIBLE -> ModDependencyKind.INCOMPATIBLE
					IModInfo.DependencyType.DISCOURAGED -> ModDependencyKind.DISCOURAGED
				},
				versionRange = dep.versionRange?.toString()?.trim()?.takeIf { it.isNotEmpty() },
				side = when (dep.side) {
					IModInfo.DependencySide.CLIENT -> ModEnvironment.CLIENT
					IModInfo.DependencySide.SERVER -> ModEnvironment.SERVER
					IModInfo.DependencySide.BOTH -> ModEnvironment.BOTH
				},
			)
		}
	}

	override val parentModId: String? = null

	override val nestedModIds: Set<String> = emptySet()

	override val isBuiltin: Boolean = id == "minecraft" || id == "neoforge"

	override val rootPaths: List<Path> by lazy {
		modFile?.contents?.contentRoots?.toList() ?: emptyList()
	}

	override val customProperties: Map<String, Any?> by lazy {
		modInfo.modProperties.toMap()
	}

	override fun findPath(path: String): Path? {
		val normalized = path.removePrefix("/")
		if (normalized.isEmpty()) return null
		for (root in rootPaths) {
			val candidate = root.resolve(normalized)
			if (Files.exists(candidate)) {
				return candidate
			}
		}
		val uri = modFile?.contents?.findFile(normalized)?.orElse(null) ?: return null
		return try {
			Path.of(uri)
		} catch (_: FileSystemNotFoundException) {
			null
		} catch (_: IllegalArgumentException) {
			null
		}
	}

	override fun openResource(path: String): InputStream? {
		val normalized = path.removePrefix("/")
		if (normalized.isEmpty()) return null
		return try {
			modFile?.contents?.openFile(normalized)
		} catch (_: IOException) {
			null
		}
	}

	private fun readConfigString(key: String): String? {
		return modInfo.config.getConfigElement<String>(key)
			.or { owningFile?.config?.getConfigElement<String>(key) ?: java.util.Optional.empty() }
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.orElse(null)
	}

	private fun readConfigBoolean(key: String): Boolean? {
		return modInfo.config.getConfigElement<Boolean>(key)
			.or { owningFile?.config?.getConfigElement<Boolean>(key) ?: java.util.Optional.empty() }
			.orElse(null)
	}

	private fun readConfigStringMap(config: IConfigurable, vararg keys: String): Map<String, String> {
		val raw = config.getConfigElement<Any>(*keys).orElse(null) ?: return emptyMap()
		return extractStringMap(raw)
	}

	private fun extractStringMap(raw: Any?): Map<String, String> {
		val map = raw as? Map<*, *> ?: return emptyMap()
		val result = LinkedHashMap<String, String>()
		for ((k, v) in map) {
			val key = k as? String ?: continue
			val value = v?.toString()?.trim() ?: continue
			if (value.isNotEmpty()) {
				result[key] = value
			}
		}
		return result
	}

	private fun parsePeople(raw: Any?): List<ModPerson> = when (raw) {
		is String -> raw.split(',')
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.map { ModPerson(it) }
		is Collection<*> -> raw
			.mapNotNull { it?.toString()?.trim() }
			.filter { it.isNotEmpty() }
			.map { ModPerson(it) }
		else -> emptyList()
	}

	override fun toString(): String = "NeoForgeModInfo(id='$id', version='$version')"

	private companion object {
		val EXTRA_LINK_KEYS = listOf(
			"sourcesURL",
			"sourceURL",
			"sources",
			"wikiURL",
			"wiki",
			"discordURL",
			"discord",
		)
	}
}

private class NeoForgeModImage(
	private val modId: String,
	private val modFile: IModFile?,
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
			return openFromModFile("assets/${id.namespace}/${id.path}")
		}

		openFromModFile(path)?.let { return it }

		if (MinecraftRuntime.isClient && modFile != null) {
			val packId = ResourcePackLoader.getPackName(modFile)
			ClientModResources.openPackRoot(packId, path)?.let { return it }
		}

		return null
	}

	private fun openFromModFile(relativePath: String): InputStream? {
		val normalized = relativePath.removePrefix("/")
		if (normalized.isEmpty()) return null
		return try {
			modFile?.contents?.openFile(normalized)
		} catch (_: IOException) {
			null
		}
	}

	override fun toString(): String = "NeoForgeModImage(modId='$modId', path='$path', blur=$blur)"
}
