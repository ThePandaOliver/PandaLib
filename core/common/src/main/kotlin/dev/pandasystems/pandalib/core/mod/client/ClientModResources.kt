package dev.pandasystems.pandalib.core.mod.client

import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.client.Minecraft
import java.io.InputStream
import java.util.regex.Pattern

/**
 * Client-only resource pack lookup helpers used by platform [dev.pandasystems.pandalib.core.mod.ModImage]
 * implementations when resolving pack assets (`namespace:path`) or pack root files (`packId#path`).
 *
 * Only touch this object after verifying [dev.pandasystems.pandalib.core.platform.MinecraftRuntime.isClient].
 */
object ClientModResources {
	private val pathSplitter = Pattern.compile("[/\\\\]")

	@JvmStatic
	fun openPackAsset(id: Identifier): InputStream? {
		val minecraft: Minecraft? = Minecraft.getInstance()
		val resourceManager = minecraft?.resourceManager ?: return null
		return resourceManager.getResource(id).map { it.open() }.orElse(null)
	}

	@JvmStatic
	fun openPackRoot(packId: String, path: String): InputStream? {
		val minecraft: Minecraft? = Minecraft.getInstance()
		val resourceManager = minecraft?.resourceManager ?: return null
		val normalized = path.removePrefix("/").removePrefix("\\")
		if (normalized.isEmpty()) return null
		val segments = pathSplitter.split(normalized)
		val pack = resourceManager.listPacks()
			.filter { it.packId() == packId }
			.findAny()
			.orElse(null)
			?: return null
		return pack.getRootResource(*segments)?.get()
	}
}
