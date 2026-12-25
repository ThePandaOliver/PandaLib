package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pandasystems.pandalib.core.event.ExplosionEvents;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Explosion.class)
public abstract class ExplosionDetonateMixin {
	@Shadow
	@Final
	private Level level;

	@Shadow
	@Final
	private ObjectArrayList<BlockPos> toBlow;

	@WrapOperation(
		method = "explode",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"
		)
	)
	private List<Entity> pandalib$onExplosionDetonate(
		Level instance,
		Entity entity,
		AABB box,
		Operation<List<Entity>> original
	) {
		List<Entity> entities = original.call(instance, entity, box);
		if (this.level instanceof ServerLevel serverLevel) {
			ExplosionEvents.dispatchDetonate(serverLevel, (Explosion) (Object) this, this.toBlow, entities);
		}
		return entities;
	}

	@Inject(method = "finalizeExplosion", at = @At("TAIL"))
	private void pandalib$onExplosionAfterBlocks(boolean spawnParticles, CallbackInfo ci) {
		if (this.level instanceof ServerLevel serverLevel) {
			ExplosionEvents.dispatchAfterBlocks(serverLevel, (Explosion) (Object) this, this.toBlow);
		}
	}
}
