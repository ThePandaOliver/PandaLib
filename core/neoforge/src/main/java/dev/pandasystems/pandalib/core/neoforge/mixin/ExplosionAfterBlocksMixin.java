package dev.pandasystems.pandalib.core.neoforge.mixin;

import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ServerExplosion.class)
public abstract class ExplosionAfterBlocksMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "interactWithBlocks", at = @At("TAIL"))
	private void pandalib$onExplosionAfterBlocks(List<BlockPos> targetBlocks, CallbackInfo ci) {
		ExplosionEvents.dispatchAfterBlocks(this.level, (ServerExplosion) (Object) this, targetBlocks);
	}
}
