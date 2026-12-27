package dev.pandasystems.pandalib.core.forge.mixin;

import dev.pandasystems.pandalib.core.event.ServerPlayerEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public class BlockBreakEventMixin {
	@Final
	@Shadow
	protected ServerPlayer player;

	@Shadow
	protected ServerLevel level;

	@Unique
	private BlockState pandalib$breakingState;

	@Unique
	private BlockEntity pandalib$breakingBlockEntity;

	@Inject(at = @At("HEAD"), method = "destroyBlock")
	private void captureBreakingBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		this.pandalib$breakingState = this.level.getBlockState(pos);
		this.pandalib$breakingBlockEntity = this.level.getBlockEntity(pos);
	}

	@Inject(
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)V"
		),
		method = "destroyBlock",
		cancellable = true
	)
	private void breakBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (ServerPlayerEvents.dispatchBlockBreakBefore(this.level, this.player, pos, this.pandalib$breakingState, this.pandalib$breakingBlockEntity)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(at = @At("RETURN"), method = "destroyBlock")
	private void onBlockBreakResult(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		BlockState state = this.pandalib$breakingState;
		BlockEntity blockEntity = this.pandalib$breakingBlockEntity;
		this.pandalib$breakingState = null;
		this.pandalib$breakingBlockEntity = null;
		if (state == null) return;
		if (cir.getReturnValue()) {
			ServerPlayerEvents.dispatchBlockBreakAfter(this.level, this.player, pos, state, blockEntity);
		} else {
			ServerPlayerEvents.dispatchBlockBreakCanceled(this.level, this.player, pos, state, blockEntity);
		}
	}
}
