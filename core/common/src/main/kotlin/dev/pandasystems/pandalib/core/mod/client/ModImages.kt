package dev.pandasystems.pandalib.core.mod.client

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.logger
import dev.pandasystems.pandalib.core.mod.ModImage
import dev.pandasystems.pandalib.core.mod.ModInfo
import dev.pandasystems.pandalib.core.modId
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.MipmapStrategy
import net.minecraft.client.renderer.texture.TextureContents
import net.minecraft.client.renderer.texture.TextureProvider
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection
import net.minecraft.server.packs.resources.ResourceManager
import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

data class ModImageTexture(
	val textureId: Identifier,
	val width: Int,
	val height: Int,
	val blur: Boolean,
) : AutoCloseable {
	override fun close() {
		ModImages.release(textureId)
	}
}

object ModImages {
	private val cachedTextures = ConcurrentHashMap<Identifier, ModImageTexture>()

	/**
	 * Reads a [ModImage] into a [NativeImage]. Caller is responsible for closing the returned image.
	 */
	@JvmStatic
	fun loadNativeImage(image: ModImage): NativeImage? {
		return try {
			image.openStream()?.use { stream ->
				NativeImage.read(stream)
			}
		} catch (e: IOException) {
			logger.warn("Failed to read mod image '{}'", image.path, e)
			null
		}
	}

	/**
	 * Loads a [ModImage] and registers it as a texture provider with Minecraft's [TextureManager].
	 */
	@JvmStatic
	fun registerTexture(textureId: Identifier, image: ModImage): ModImageTexture? {
		val nativeImage = loadNativeImage(image) ?: return null
		val width = nativeImage.width
		val height = nativeImage.height
		val blur = image.blur

		val initialImage = AtomicReference<NativeImage?>(nativeImage)
		val provider = object : TextureProvider<TextureContents, TextureResources> {
			override fun prepareState(resourceManager: ResourceManager, identifier: Identifier): TextureContents {
				val img = initialImage.getAndSet(null)
					?: loadNativeImage(image)
					?: return TextureContents.createMissing()
				return TextureContents(img, TextureMetadataSection(blur, true, MipmapStrategy.AUTO, 0.0f))
			}

			override fun missingState(): TextureContents = TextureContents.createMissing()

			override fun createTexture(state: TextureContents, identifier: Identifier): TextureResources {
				val sampler = RenderSystem.getSamplerCache().getClampToEdge(
					if (blur) FilterMode.LINEAR else FilterMode.NEAREST
				)
				return TextureResources.from2dImage(identifier::toString, state.image(), sampler)
			}

			override fun dumpContents(identifier: Identifier, outputDirectory: Path, texture: TextureResources) {
				texture.dumpContents(identifier, outputDirectory)
			}

			override fun releaseTexture(texture: TextureResources) {
				texture.close()
			}
		}

		Minecraft.getInstance().textureManager.registerProvider(textureId, provider)
		return ModImageTexture(
			textureId = textureId,
			width = width,
			height = height,
			blur = blur,
		)
	}

	/**
	 * Loads and caches a mod's icon texture under a deterministic PandaLib texture [Identifier].
	 */
	@JvmStatic
	@JvmOverloads
	fun getOrLoadIcon(mod: ModInfo, preferredSize: Int = 128): ModImageTexture? {
		val image = mod.getIcon(preferredSize) ?: return null
		val textureId = Identifier.fromNamespaceAndPath(
			modId,
			"mod/icon/${sanitizePathSegment(mod.id)}/$preferredSize"
		)
		cachedTextures[textureId]?.let { return it }
		val loaded = registerTexture(textureId, image) ?: return null
		cachedTextures[textureId] = loaded
		return loaded
	}

	/**
	 * Loads and caches a mod's banner texture under a deterministic PandaLib texture [Identifier].
	 */
	@JvmStatic
	fun getOrLoadBanner(mod: ModInfo): ModImageTexture? {
		val image = mod.banner ?: return null
		val textureId = Identifier.fromNamespaceAndPath(
			modId,
			"mod/banner/${sanitizePathSegment(mod.id)}"
		)
		cachedTextures[textureId]?.let { return it }
		val loaded = registerTexture(textureId, image) ?: return null
		cachedTextures[textureId] = loaded
		return loaded
	}

	/**
	 * Releases a single previously registered texture from Minecraft's [TextureManager] and the cache.
	 */
	@JvmStatic
	fun release(textureId: Identifier) {
		cachedTextures.remove(textureId)
		Minecraft.getInstance().textureManager.release(textureId)
	}

	/**
	 * Releases all textures cached by [getOrLoadIcon] and [getOrLoadBanner].
	 */
	@JvmStatic
	fun clearCache() {
		val textureManager = Minecraft.getInstance().textureManager
		val keys = cachedTextures.keys.toList()
		cachedTextures.clear()
		for (textureId in keys) {
			textureManager.release(textureId)
		}
	}

	private fun sanitizePathSegment(value: String): String {
		val sb = StringBuilder(value.length)
		for (ch in value.lowercase()) {
			if (ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '_' || ch == '-') {
				sb.append(ch)
			} else {
				sb.append('_')
			}
		}
		return sb.toString().ifEmpty { "unknown" }
	}
}
