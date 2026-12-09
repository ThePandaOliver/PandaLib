package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ExplosionStartMixin {
	@Inject(
		method = "explode",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/ServerExplosion;explode()I"
		),
		cancellable = true
	)
	private void pandalib$onExplosionStart(CallbackInfo ci, @Local ServerExplosion explosion) {
		if (ExplosionEvents.dispatchStart((ServerLevel) (Object) this, explosion)) {
			ci.cancel();
		}
	}
}
