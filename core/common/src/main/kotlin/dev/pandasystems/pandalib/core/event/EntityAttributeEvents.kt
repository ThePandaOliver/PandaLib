package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeSupplier

fun interface EntityAttributeRegistrar {
	fun register(type: EntityType<out LivingEntity>, attributes: AttributeSupplier)
}

class RegisterEntityAttributesEventContext(
	private val registrar: EntityAttributeRegistrar,
) {
	fun register(type: EntityType<out LivingEntity>, attributes: AttributeSupplier) {
		registrar.register(type, attributes)
	}

	fun register(type: EntityType<out LivingEntity>, builder: AttributeSupplier.Builder) {
		registrar.register(type, builder.build())
	}
}

object EntityAttributeEvents {
	@JvmStatic
	val registerAttributes: Event<RegisterEntityAttributesEventContext>
		get() = CorePlatforms.common.events.registerEntityAttributes
}
