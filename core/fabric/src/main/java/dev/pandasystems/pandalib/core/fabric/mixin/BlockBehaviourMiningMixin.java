package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pandasystems.pandalib.core.event.PlayerMiningEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockBehaviour.class)
public abstract class BlockBehaviourMiningMixin {
	@WrapOperation(
		method = "getDestroyProgress",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;)F"
		)
	)
	private float pandalib$onBreakSpeed(
		Player player,
		BlockState targetState,
		Operation<Float> original,
		BlockState state,
		Player methodPlayer,
		BlockGetter level,
		BlockPos pos
	) {
		float originalSpeed = original.call(player, targetState);
		return PlayerMiningEvents.dispatchBreakSpeed(player, level, pos, targetState, originalSpeed);
	}

	@WrapOperation(
		method = "getDestroyProgress",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean pandalib$onHarvestCheckProgress(
		Player player,
		BlockState targetState,
		Operation<Boolean> original,
		BlockState state,
		Player methodPlayer,
		BlockGetter level,
		BlockPos pos
	) {
		boolean canHarvest = original.call(player, targetState);
		return PlayerMiningEvents.dispatchHarvestCheck(player, level, pos, targetState, canHarvest);
	}
}
