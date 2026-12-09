package dev.pandasystems.pandalib.core.mod

import java.io.InputStream
import java.nio.file.Path

enum class ModEnvironment {
	CLIENT,
	SERVER,
	BOTH,
}

enum class ModDependencyKind {
	REQUIRED,
	OPTIONAL,
	RECOMMENDED,
	INCOMPATIBLE,
	DISCOURAGED,
}

data class ModPerson @JvmOverloads constructor(
	val name: String,
	val contact: Map<String, String> = emptyMap(),
)

data class ModDependency @JvmOverloads constructor(
	val modId: String,
	val kind: ModDependencyKind,
	val versionRange: String? = null,
	val side: ModEnvironment = ModEnvironment.BOTH,
)

data class ModLinks @JvmOverloads constructor(
	val homepage: String? = null,
	val sources: String? = null,
	val issues: String? = null,
	val wiki: String? = null,
	val discord: String? = null,
	val updateUrl: String? = null,
	val licenseUrl: String? = null,
	val custom: Map<String, String> = emptyMap(),
) {
	val all: Map<String, String> = buildMap {
		homepage?.let { put("homepage", it) }
		sources?.let { put("sources", it) }
		issues?.let { put("issues", it) }
		wiki?.let { put("wiki", it) }
		discord?.let { put("discord", it) }
		updateUrl?.let { put("update", it) }
		licenseUrl?.let { put("license", it) }
		for ((key, value) in custom) {
			putIfAbsent(key, value)
		}
	}

	val isEmpty: Boolean
		get() = all.isEmpty()

	operator fun get(key: String): String? {
		all[key]?.let { return it }
		return all.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
	}

	companion object {
		@JvmField
		val EMPTY = ModLinks()
	}
}

interface ModImage {
	/**
	 * Raw image path or resource location string declared by the mod metadata.
	 */
	val path: String

	/**
	 * Whether linear filtering (blurring) is recommended when scaling this image.
	 */
	val blur: Boolean
		get() = false

	/**
	 * Opens a new input stream for reading the image data, or returns `null` if unavailable.
	 */
	fun openStream(): InputStream?

	/**
	 * Reads all bytes of the image, or returns `null` if unavailable.
	 */
	fun readBytes(): ByteArray? = openStream()?.use { it.readBytes() }
}

interface ModInfo {
	val id: String
	val displayName: String
	val version: String
	val description: String

	val authors: List<ModPerson>
	val contributors: List<ModPerson>
	val credits: String?
	val licenses: List<String>

	val environment: ModEnvironment
	val links: ModLinks

	val icon: ModImage?
	val banner: ModImage?

	fun getIcon(preferredSize: Int): ModImage? = icon

	val provides: Set<String>
	val dependencies: List<ModDependency>
	val parentModId: String?
	val nestedModIds: Set<String>
	val isBuiltin: Boolean

	val rootPaths: List<Path>
	val customProperties: Map<String, Any?>

	fun findPath(path: String): Path?
	fun openResource(path: String): InputStream?
}
