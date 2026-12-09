package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pandasystems.pandalib.core.event.PlayerMiningEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMiningMixin {
	@Shadow
	protected ServerLevel level;

	@Shadow
	@Final
	protected ServerPlayer player;

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean pandalib$onHarvestCheckDestroy(
		ServerPlayer player,
		BlockState state,
		Operation<Boolean> original,
		BlockPos pos
	) {
		boolean canHarvest = original.call(player, state);
		return PlayerMiningEvents.dispatchHarvestCheck(player, this.level, pos, state, canHarvest);
	}

	@Inject(
		method = "handleBlockBreakAction",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;STOP_DESTROY_BLOCK:Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"
		),
		cancellable = true
	)
	private void pandalib$onStopMining(
		BlockPos pos,
		ServerboundPlayerActionPacket.Action action,
		Direction direction,
		int maxBuildHeight,
		int sequence,
		CallbackInfo ci
	) {
		if (action != ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK) {
			return;
		}
		BlockState state = this.level.getBlockState(pos);
		if (PlayerMiningEvents.dispatchStopMining(this.player, this.level, pos, direction, state)) {
			this.player.connection.send(new ClientboundBlockUpdatePacket(pos, state));
			ci.cancel();
		}
	}

	@Inject(
		method = "handleBlockBreakAction",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;ABORT_DESTROY_BLOCK:Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"
		)
	)
	private void pandalib$onAbortMining(
		BlockPos pos,
		ServerboundPlayerActionPacket.Action action,
		Direction direction,
		int maxBuildHeight,
		int sequence,
		CallbackInfo ci
	) {
		if (action != ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK) {
			return;
		}
		BlockState state = this.level.getBlockState(pos);
		PlayerMiningEvents.dispatchAbortMining(this.player, this.level, pos, direction, state);
	}
}
