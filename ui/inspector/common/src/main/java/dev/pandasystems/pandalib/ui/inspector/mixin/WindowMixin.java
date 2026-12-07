package dev.pandasystems.pandalib.ui.inspector.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the game window is being dragged, Windows keeps the main thread inside its move loop, so no frames run. These
 * callbacks still do, and let the inspector's window keep up.
 */
@Mixin(Window.class)
public class WindowMixin {
	@Inject(method = {"onMove", "onResize"}, at = @At("RETURN"))
	private void pandalib$inspectorFollows(long handle, int x, int y, CallbackInfo info) {
		InspectorOverlay.INSTANCE.gameWindowChanged();
	}
}
