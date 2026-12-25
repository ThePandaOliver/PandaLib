package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ExplosionStartMixin {
	@Inject(
		method = "explode",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Explosion;explode()V"
		),
		cancellable = true
	)
	private void pandalib$onExplosionStart(CallbackInfoReturnable<Explosion> cir, @Local Explosion explosion) {
		if (ExplosionEvents.dispatchStart((ServerLevel) (Object) this, explosion)) {
			cir.setReturnValue(explosion);
		}
	}
}
