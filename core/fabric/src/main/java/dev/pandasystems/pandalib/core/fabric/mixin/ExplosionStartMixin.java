package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class ExplosionStartMixin {
	@Inject(
		method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;ZLnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/Explosion;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Explosion;explode()V"
		),
		cancellable = true
	)
	private void pandalib$onExplosionStart(CallbackInfoReturnable<Explosion> cir, @Local Explosion explosion) {
		if ((Object) this instanceof ServerLevel serverLevel && ExplosionEvents.dispatchStart(serverLevel, explosion)) {
			cir.setReturnValue(explosion);
		}
	}
}
