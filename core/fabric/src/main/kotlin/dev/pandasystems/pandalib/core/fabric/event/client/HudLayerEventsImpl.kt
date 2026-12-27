package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.event.client.HudLayer
import dev.pandasystems.pandalib.core.event.client.HudLayerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer
import dev.pandasystems.pandalib.core.handles.Identifier
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

internal object HudLayerEventsImpl {
	private data class RegisteredLayer(val id: Identifier, val layer: HudLayer)

	private val layers = CopyOnWriteArrayList<RegisteredLayer>()
	private val callbackRegistered = AtomicBoolean(false)

	private val registrar = object : HudLayerRegistrar {
		override fun addFirst(id: Identifier, layer: HudLayer) {
			ensureCallbackRegistered()
			layers.add(0, RegisteredLayer(id, layer))
		}

		override fun addLast(id: Identifier, layer: HudLayer) {
			ensureCallbackRegistered()
			layers.add(RegisteredLayer(id, layer))
		}

		override fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer) {
			ensureCallbackRegistered()
			val index = layers.indexOfFirst { it.id == anchor }
			if (index >= 0) {
				layers.add(index, RegisteredLayer(id, layer))
			} else {
				layers.add(RegisteredLayer(id, layer))
			}
		}

		override fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer) {
			ensureCallbackRegistered()
			val index = layers.indexOfFirst { it.id == anchor }
			if (index >= 0) {
				layers.add(index + 1, RegisteredLayer(id, layer))
			} else {
				layers.add(RegisteredLayer(id, layer))
			}
		}

		override fun resolveAnchor(layer: VanillaHudLayer): Identifier =
			Identifier.withDefaultNamespace(layer.name.lowercase())
	}

	private val registerLayersEvent = StickyEvent {
		RegisterHudLayersEventContext(registrar)
	}

	val registerLayers: Event<RegisterHudLayersEventContext>
		get() = registerLayersEvent

	internal fun initialize() {
		registerLayersEvent.dispatchOnce(RegisterHudLayersEventContext(registrar))
	}

	private fun ensureCallbackRegistered() {
		if (!callbackRegistered.compareAndSet(false, true)) return
		HudRenderCallback.EVENT.register { graphics, deltaTracker ->
			for (entry in layers) {
				entry.layer.render(graphics, deltaTracker)
			}
		}
	}
}
