package dev.pandasystems.pandalib.core.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pandasystems.pandalib.core.event.BlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockItem.class)
public abstract class BlockPlaceMixin {
	@WrapOperation(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean pandalib$onBlockPlace(
		BlockItem instance,
		BlockPlaceContext context,
		BlockState state,
		Operation<Boolean> original
	) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		BlockState placedAgainst = level.getBlockState(pos.relative(context.getClickedFace().getOpposite()));
		if (BlockEvents.dispatchBlockPlace(level, pos, state, placedAgainst, context.getPlayer())) {
			return false;
		}
		return original.call(instance, context, state);
	}
}
