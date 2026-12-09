package dev.pandasystems.pandalib.core.mod

import dev.pandasystems.pandalib.core.command.ClientCommandRegistrationContext
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreenFactory
import dev.pandasystems.pandalib.core.mod.client.ModConfigScreens
import dev.pandasystems.pandalib.core.mod.client.createConfigScreen
import dev.pandasystems.pandalib.core.mod.client.hasConfigScreen
import dev.pandasystems.pandalib.core.platform.ClientEventPlatform
import dev.pandasystems.pandalib.core.platform.CommonEventPlatform
import dev.pandasystems.pandalib.core.platform.CoreClientPlatform
import dev.pandasystems.pandalib.core.platform.CorePlatform
import dev.pandasystems.pandalib.core.platform.RuntimeEnvironment
import dev.pandasystems.pandalib.core.platform.RuntimeType
import dev.pandasystems.pandalib.core.platform.Services
import dev.pandasystems.pandalib.core.registry.DeferredRegistry
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.core.Registry
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Path
import java.util.function.Supplier
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ModApiTest {
	@AfterTest
	fun cleanupOverrides() {
		Services.clearOverride(CorePlatform::class.java)
		Services.clearOverride(CoreClientPlatform::class.java)
	}

	@Test
	fun `ModLinksBuilder normalizes well-known keys, preserves custom links, and ignores blanks`() {
		val links = ModLinksBuilder()
			.put("displayURL", " https://example.com ")
			.put("homepage", "https://ignored-second.example.com")
			.put("issueTrackerURL", "https://github.com/org/mod/issues")
			.put("sourcesURL", "https://github.com/org/mod")
			.put("modmenu.wiki", "https://wiki.example.com")
			.put("modmenu.discord", "https://discord.gg/mod")
			.put("updateJSONURL", "https://example.com/updates.json")
			.put("licenseURL", "https://example.com/license")
			.put("modmenu.modrinth", "https://modrinth.com/mod/example")
			.put("blankKey", "   ")
			.build()

		assertFalse(links.isEmpty)
		assertEquals("https://example.com", links.homepage)
		assertEquals("https://github.com/org/mod", links.sources)
		assertEquals("https://github.com/org/mod/issues", links.issues)
		assertEquals("https://wiki.example.com", links.wiki)
		assertEquals("https://discord.gg/mod", links.discord)
		assertEquals("https://example.com/updates.json", links.updateUrl)
		assertEquals("https://example.com/license", links.licenseUrl)
		assertEquals(mapOf("modmenu.modrinth" to "https://modrinth.com/mod/example"), links.custom)

		assertEquals("https://example.com", links["homepage"])
		assertEquals("https://example.com", links["HOMEPAGE"])
		assertEquals("https://modrinth.com/mod/example", links["MODMENU.MODRINTH"])
		assertNull(links["blankKey"])
		assertTrue(ModLinksBuilder().put("homepage", "  ").build().isEmpty)
	}

	@Test
	fun `LoadedMods queries mods, metadata, images, and missing ids cleanly`() {
		val panda = FakeModInfo(
			id = "pandalib",
			displayName = "PandaLib",
			version = "1.0.0",
			description = "Library mod",
			iconBytes = byteArrayOf(10, 20, 30),
			bannerBytes = byteArrayOf(40, 50, 60),
		)
		val builtin = FakeModInfo(
			id = "minecraft",
			displayName = "Minecraft",
			version = "26.2",
			description = "Minecraft",
			isBuiltin = true,
		)

		Services.registerOverride(CorePlatform::class.java, FakeCorePlatform(listOf(panda, builtin)))

		assertEquals(2, LoadedMods.count)
		assertEquals(setOf("pandalib", "minecraft"), LoadedMods.ids)
		assertEquals(listOf("pandalib", "minecraft"), LoadedMods.all.map { it.id })
		assertTrue("pandalib" in LoadedMods)
		assertTrue(LoadedMods.isLoaded("minecraft"))
		assertFalse("unknown" in LoadedMods)

		val fetched = LoadedMods["pandalib"]
		assertNotNull(fetched)
		assertEquals("PandaLib", fetched.displayName)
		assertEquals("1.0.0", fetched.version)
		assertContentEquals(byteArrayOf(10, 20, 30), fetched.icon?.readBytes())
		assertContentEquals(byteArrayOf(40, 50, 60), fetched.banner?.readBytes())
		assertTrue(LoadedMods.require("minecraft").isBuiltin)
		assertTrue(LoadedMods.find("pandalib").isPresent)
		assertFalse(LoadedMods.find("missing").isPresent)

		assertFailsWith<NoSuchElementException> {
			LoadedMods.require("missing")
		}
	}

	@Test
	fun `ModConfigScreens registers, queries, and creates config screens via facade and ModInfo extensions`() {
		val panda = FakeModInfo(id = "pandalib", displayName = "PandaLib", version = "1.0.0")
		Services.registerOverride(CorePlatform::class.java, FakeCorePlatform(listOf(panda)))
		Services.registerOverride(CoreClientPlatform::class.java, FakeCoreClientPlatform())

		assertFalse(ModConfigScreens.hasConfigScreen("pandalib"))
		assertFalse(panda.hasConfigScreen)
		assertTrue(ModConfigScreens.getModIdsWithConfigScreens().isEmpty())

		var capturedParent: Screen? = null
		var calls = 0
		ModConfigScreens.register("pandalib") { parent ->
			calls++
			capturedParent = parent
			null
		}

		assertTrue(ModConfigScreens.hasConfigScreen("pandalib"))
		assertTrue(panda.hasConfigScreen)
		assertEquals(setOf("pandalib"), ModConfigScreens.getModIdsWithConfigScreens())
		assertNull(ModConfigScreens.createConfigScreen("pandalib"))
		assertNull(panda.createConfigScreen())
		assertEquals(2, calls)
		assertNull(capturedParent)
		assertNull(ModConfigScreens.createConfigScreen("other"))
	}

	private class InMemoryModImage(
		override val path: String,
		private val bytes: ByteArray,
		override val blur: Boolean = false,
	) : ModImage {
		override fun openStream(): InputStream = ByteArrayInputStream(bytes)
	}

	private class FakeModInfo(
		override val id: String,
		override val displayName: String,
		override val version: String,
		override val description: String = "",
		override val isBuiltin: Boolean = false,
		iconBytes: ByteArray? = null,
		bannerBytes: ByteArray? = null,
	) : ModInfo {
		override val authors: List<ModPerson> = listOf(ModPerson("The Panda Oliver"))
		override val contributors: List<ModPerson> = emptyList()
		override val credits: String? = null
		override val licenses: List<String> = listOf("LGPL-3.0")
		override val environment: ModEnvironment = ModEnvironment.BOTH
		override val links: ModLinks = ModLinksBuilder()
			.homepage("https://example.com/$id")
			.build()
		override val icon: ModImage? = iconBytes?.let { InMemoryModImage("assets/$id/icon.png", it) }
		override val banner: ModImage? = bannerBytes?.let { InMemoryModImage("assets/$id/banner.png", it, blur = true) }
		override val provides: Set<String> = emptySet()
		override val dependencies: List<ModDependency> = emptyList()
		override val parentModId: String? = null
		override val nestedModIds: Set<String> = emptySet()
		override val rootPaths: List<Path> = emptyList()
		override val customProperties: Map<String, Any?> = emptyMap()

		override fun findPath(path: String): Path? = null
		override fun openResource(path: String): InputStream? = null
	}

	private class FakeCorePlatform(
		modList: List<ModInfo>,
	) : CorePlatform {
		private val byId = modList.associateBy { it.id }

		override val runtime = CorePlatform.RuntimeInfo(RuntimeType.FABRIC, RuntimeEnvironment.CLIENT, true)
		override val paths = CorePlatform.PathsInfo(Path.of("game"), Path.of("config"), Path.of("mods"))
		override val mods: ModPlatform = object : ModPlatform {
			override val mods: Collection<ModInfo> = byId.values
			override fun getMod(modId: String): ModInfo? = byId[modId]
		}
		override val commandRegistration: Event<CommandRegistrationContext> = event()
		override val events: CommonEventPlatform
			get() = error("Unused in ModApiTest")

		override fun <T : Any> createRegistry(registryKey: ResourceKey<out Registry<T>>): DeferredRegistry<T> =
			error("Unused in ModApiTest")
	}

	private class FakeCoreClientPlatform : CoreClientPlatform {
		private val factories = LinkedHashMap<String, ModConfigScreenFactory>()

		override val clientCommandRegistration: Event<ClientCommandRegistrationContext> = event()
		override val events: ClientEventPlatform
			get() = error("Unused in ModApiTest")
		override val modConfigScreens: ModConfigScreenPlatform = object : ModConfigScreenPlatform {
			override fun register(modId: String, factory: ModConfigScreenFactory) {
				factories[modId] = factory
			}

			override fun hasConfigScreen(modId: String): Boolean = modId in factories

			override fun createConfigScreen(modId: String, parent: Screen?): Screen? =
				factories[modId]?.create(parent)

			override fun getRegisteredModIds(): Set<String> = factories.keys.toSet()
		}

		override fun <T : Entity> registerEntityRenderer(
			type: Supplier<out EntityType<out T>>,
			provider: EntityRendererProvider<T>,
		) = Unit

		override fun <T : BlockEntity, S : BlockEntityRenderState> registerBlockEntityRenderer(
			type: Supplier<out BlockEntityType<out T>>,
			provider: BlockEntityRendererProvider<T, S>,
		) = Unit
	}
}
