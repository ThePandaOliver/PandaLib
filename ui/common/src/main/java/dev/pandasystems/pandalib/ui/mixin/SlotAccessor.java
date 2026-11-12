package dev.pandasystems.pandalib.ui.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Slot.class)
public interface SlotAccessor {
	@Mutable
	@Accessor("x")
	void pandalib$setX(int x);

	@Mutable
	@Accessor("y")
	void pandalib$setY(int y);
}
