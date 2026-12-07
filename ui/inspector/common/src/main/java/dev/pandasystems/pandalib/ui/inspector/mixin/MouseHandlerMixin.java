package dev.pandasystems.pandalib.ui.inspector.mixin;

import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void pandalib$inspectorClick(long handle, MouseButtonInfo button, int action, CallbackInfo info) {
		if (InspectorOverlay.INSTANCE.onMouseButton(button.button(), action == 1)) info.cancel();
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void pandalib$inspectorScroll(long handle, double xOffset, double yOffset, CallbackInfo info) {
		if (InspectorOverlay.INSTANCE.onMouseScroll(xOffset, yOffset)) info.cancel();
	}
}
