package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.LivingEntity

data class LivingAllowDamageEventContext @JvmOverloads constructor(
	val entity: LivingEntity,
	val source: DamageSource,
	val amount: Float,
	override var isCanceled: Boolean = false,
) : Cancellable

data class LivingAfterDamageEventContext(
	val entity: LivingEntity,
	val source: DamageSource,
	val baseDamageTaken: Float,
	val damageTaken: Float,
	val blocked: Boolean,
)

data class LivingAllowDeathEventContext @JvmOverloads constructor(
	val entity: LivingEntity,
	val source: DamageSource,
	val damageAmount: Float? = null,
	override var isCanceled: Boolean = false,
) : Cancellable

data class LivingDeathEventContext(
	val entity: LivingEntity,
	val source: DamageSource,
)

object ServerLivingEntityEvents {
	@JvmStatic
	val allowDamage: Event<LivingAllowDamageEventContext>
		get() = CorePlatforms.common.events.livingAllowDamage

	@JvmStatic
	val afterDamage: Event<LivingAfterDamageEventContext>
		get() = CorePlatforms.common.events.livingAfterDamage

	@JvmStatic
	val allowDeath: Event<LivingAllowDeathEventContext>
		get() = CorePlatforms.common.events.livingAllowDeath

	@JvmStatic
	val afterDeath: Event<LivingDeathEventContext>
		get() = CorePlatforms.common.events.livingAfterDeath
}
