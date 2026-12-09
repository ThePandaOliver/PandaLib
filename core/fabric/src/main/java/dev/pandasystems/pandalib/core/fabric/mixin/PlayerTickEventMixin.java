package dev.pandasystems.pandalib.core.fabric.mixin;

import dev.pandasystems.pandalib.core.event.PlayerTickEvents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public class PlayerTickEventMixin {
	@Inject(at = @At("HEAD"), method = "tick")
	private void onPreTick(CallbackInfo ci) {
		PlayerTickEvents.dispatchPrePlayerTick((Player) (Object) this);
	}

	@Inject(at = @At("RETURN"), method = "tick")
	private void onPostTick(CallbackInfo ci) {
		PlayerTickEvents.dispatchPostPlayerTick((Player) (Object) this);
	}
}
