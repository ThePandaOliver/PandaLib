package dev.pandasystems.pandalib.ui.minecraft

import dev.pandasystems.pandalib.ui.hotreload.HotReload
import dev.pandasystems.pandalib.ui.hotreload.HotReloadEvent
import dev.pandasystems.pandalib.ui.hotreload.ReloadTimings
import dev.pandasystems.pandalib.ui.mixin.PackRepositoryAccessor
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.network.chat.Component
import net.minecraft.server.packs.PackLocationInfo
import net.minecraft.server.packs.PackSelectionConfig
import net.minecraft.server.packs.PathPackResources
import net.minecraft.server.packs.repository.Pack
import net.minecraft.server.packs.repository.PackCompatibility
import net.minecraft.server.packs.repository.PackSource
import net.minecraft.server.packs.repository.RepositorySource
import net.minecraft.world.flag.FeatureFlagSet
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Optional

/** Applies what the hot reload agent reports to the running game. Only does anything in a hot reload client. */
object MinecraftHotReload {
	private const val RESOURCES = "pandalib.hotreload.resources"

	private val logger = LoggerFactory.getLogger("PandaLib hot reload")
	private val reloadToast = SystemToast.SystemToastId(3000)
	private val restartToast = SystemToast.SystemToastId(10000)
	private var started = false
	private var packsAdded = false

	/** A reload whose UI has not been created again yet. Written on the render thread. */
	@Volatile
	private var pending: PendingReport? = null

	private class PendingReport(val classes: Int, val timings: ReloadTimings, val restart: Boolean, val since: Long)

	/** How long to wait for a UI to be drawn before reporting that there was none. */
	private const val NO_UI_AFTER_NANOS = 500_000_000L

	/** Called by the loader modules when the client starts. */
	@Synchronized
	fun start() {
		if (!HotReload.isActive || started) return
		started = true
		val thread = Thread({
			while (true) {
				Thread.sleep(20)
				val events = HotReload.poll()
				if (events.isNotEmpty()) {
					// Executed on the render thread, between frames
					Minecraft.getInstance().execute { events.forEach(::handle) }
				}
				// Runs between frames, so what a frame recreated is complete
				if (pending != null) Minecraft.getInstance().execute(::report)
			}
		}, "PandaLib hot reload events")
		thread.isDaemon = true
		thread.start()
		logger.info("Hot reload is active")
	}

	private fun handle(event: HotReloadEvent) {
		try {
			when (event) {
				is HotReloadEvent.Classes -> onClasses(event)
				HotReloadEvent.Resources -> onResources()
			}
		} catch (e: Exception) {
			logger.error("Could not apply a reload", e)
		}
	}

	private fun onClasses(event: HotReloadEvent.Classes) {
		report(force = true) // an earlier reload still waiting
		val count = event.reloaded.size
		if (count > 0) {
			HotReload.reload(event.reloaded)
			logger.debug("Reloaded {}", event.reloaded.joinToString())
		}
		val reasons = event.restartReasons
		if (reasons.isNotEmpty()) {
			reasons.forEach { logger.warn("Restart needed: {}", it) }
			val more = if (reasons.size > 1) " (+${reasons.size - 1} more, see log)" else ""
			toast(restartToast, "Restart needed", reasons.first() + more)
		}
		val timings = event.timings ?: return
		pending = PendingReport(count, timings, reasons.isNotEmpty(), System.nanoTime())
		if (count == 0) report(force = true) // nothing to wait for
	}

	private fun report() = report(force = false)

	/** Logs the timings of the pending reload, and shows them, once its UI is back. */
	private fun report(force: Boolean) {
		val waiting = pending ?: return
		val recomposeNanos = HotReload.takeRecompositionNanos()
		if (recomposeNanos == null && !force && System.nanoTime() - waiting.since < NO_UI_AFTER_NANOS) return
		pending = null
		val recompose = recomposeNanos?.let { it / 1_000_000 }
		val line = waiting.timings.describe(waiting.classes, recompose)
		HotReload.lastReport = line
		logger.info(line)
		if (waiting.restart) return // that toast matters more
		val classes = if (waiting.classes == 1) "class" else "classes"
		toast(reloadToast, "Reloaded ${waiting.classes} $classes · ${waiting.timings.totalMillis(recompose)} ms", "")
	}

	private fun onResources() {
		val minecraft = Minecraft.getInstance()
		addResourcePacks(minecraft)
		minecraft.reloadResourcePacks().thenRunAsync({
			HotReload.recreateCompositions()
			toast(reloadToast, "Reloaded resources", "")
		}, minecraft)
	}

	/** Puts the source resource directories on top of everything, so edits show without a build. */
	private fun addResourcePacks(minecraft: Minecraft) {
		if (packsAdded) return
		packsAdded = true
		val directories = System.getProperty(RESOURCES, "").split(File.pathSeparator)
			.filter { it.isNotBlank() }
			.map(Path::of)
			.filter { Files.isDirectory(it.resolve("assets")) }
		if (directories.isEmpty()) return

		val source = RepositorySource { consumer ->
			directories.forEachIndexed { index, directory ->
				val title = Component.literal("Hot reload: $directory")
				consumer.accept(
					Pack(
						PackLocationInfo("pandalib_hotreload_$index", title, PackSource.DEFAULT, Optional.empty()),
						PathPackResources.PathResourcesSupplier(directory),
						Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), emptyList()),
						PackSelectionConfig(true, Pack.Position.TOP, false)
					)
				)
			}
		}
		val repository = minecraft.resourcePackRepository as PackRepositoryAccessor
		repository.`pandalib$setSources`(LinkedHashSet(repository.`pandalib$getSources`()).apply { add(source) })
	}

	private fun toast(id: SystemToast.SystemToastId, title: String, message: String) {
		SystemToast.addOrUpdate(
			Minecraft.getInstance().gui.toastManager(),
			id,
			Component.literal(title),
			Component.literal(message)
		)
	}
}
