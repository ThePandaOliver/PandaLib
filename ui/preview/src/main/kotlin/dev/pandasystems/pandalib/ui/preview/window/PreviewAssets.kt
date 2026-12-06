package dev.pandasystems.pandalib.ui.preview.window

import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/** How a sprite stretches to its size, from its `.mcmeta` file. */
internal class SpriteScaling(val nineSlice: Boolean, val left: Int, val top: Int, val right: Int, val bottom: Int)

internal class PreviewSprite(val image: BufferedImage, val scaling: SpriteScaling)

/** Reads Minecraft's textures from the assets that are on the class path, the same ones the game would load. */
internal object PreviewAssets {
	private val images = HashMap<String, BufferedImage?>()
	private val sprites = HashMap<String, PreviewSprite?>()

	@Synchronized
	fun image(namespace: String, path: String): BufferedImage? = images.getOrPut("$namespace:$path") {
		open("assets/$namespace/$path")?.use { runCatching { ImageIO.read(it) }.getOrNull() }
	}

	@Synchronized
	fun sprite(namespace: String, path: String): PreviewSprite? = sprites.getOrPut("$namespace:$path") {
		val file = "textures/gui/sprites/$path.png"
		val image = image(namespace, file) ?: return@getOrPut null
		val meta = open("assets/$namespace/$file.mcmeta")?.use { String(it.readBytes()) }.orEmpty()
		PreviewSprite(image, scaling(meta))
	}

	/** Empty when the jar does not have the assets, which means the preview would draw nothing useful. */
	fun available(): Boolean = open("assets/minecraft/textures/font/ascii.png")?.use { true } ?: false

	private fun open(resource: String) = PreviewAssets::class.java.classLoader.getResourceAsStream(resource)

	private fun scaling(meta: String): SpriteScaling {
		if (!Regex("\"type\"\\s*:\\s*\"nine_slice\"").containsMatchIn(meta)) return SpriteScaling(false, 0, 0, 0, 0)
		fun number(name: String) = Regex("\"$name\"\\s*:\\s*(\\d+)").find(meta)?.groupValues?.get(1)?.toInt()
		val border = Regex("\"border\"\\s*:\\s*(\\d+)").find(meta)?.groupValues?.get(1)?.toInt() ?: 0
		return SpriteScaling(true, number("left") ?: border, number("top") ?: border, number("right") ?: border, number("bottom") ?: border)
	}
}
