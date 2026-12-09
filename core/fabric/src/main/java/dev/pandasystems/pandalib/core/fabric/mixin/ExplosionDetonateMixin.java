package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerExplosion.class)
public abstract class ExplosionDetonateMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Unique
	private List<BlockPos> pandalib$pendingBlocks;

	@WrapOperation(
		method = "explode",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/ServerExplosion;calculateExplodedPositions()Ljava/util/List;"
		)
	)
	private List<BlockPos> pandalib$captureExplodedPositions(ServerExplosion instance, Operation<List<BlockPos>> original) {
		List<BlockPos> blocks = original.call(instance);
		this.pandalib$pendingBlocks = blocks;
		return blocks;
	}

	@WrapOperation(
		method = "hurtEntities",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"
		)
	)
	private List<Entity> pandalib$onExplosionDetonate(
		ServerLevel instance,
		Entity entity,
		AABB box,
		Operation<List<Entity>> original
	) {
		List<Entity> entities = original.call(instance, entity, box);
		List<BlockPos> blocks = this.pandalib$pendingBlocks != null ? this.pandalib$pendingBlocks : new ArrayList<>();
		ExplosionEvents.dispatchDetonate(this.level, (ServerExplosion) (Object) this, blocks, entities);
		return entities;
	}

	@Inject(method = "interactWithBlocks", at = @At("TAIL"))
	private void pandalib$onExplosionAfterBlocks(List<BlockPos> targetBlocks, CallbackInfo ci) {
		ExplosionEvents.dispatchAfterBlocks(this.level, (ServerExplosion) (Object) this, targetBlocks);
	}

	@Inject(method = "explode", at = @At("RETURN"))
	private void pandalib$clearPendingBlocks(CallbackInfoReturnable<Integer> cir) {
		this.pandalib$pendingBlocks = null;
	}
}
