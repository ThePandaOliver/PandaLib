package dev.pandasystems.pandalib.ui.inspector.mixin;

import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void pandalib$inspectorKey(long handle, int action, KeyEvent event, CallbackInfo info) {
		if (action == 1 && InspectorOverlay.INSTANCE.onKeyPress(event)) info.cancel();
	}
}
