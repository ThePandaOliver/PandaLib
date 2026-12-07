package dev.pandasystems.pandalib.ui.inspector.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {
	/** The inspector's window follows the game's, also while nothing is drawn, such as when minimized. */
	@Inject(method = "runTick", at = @At("HEAD"))
	private void pandalib$inspectorTick(boolean advanceGameTime, CallbackInfo info) {
		InspectorOverlay.INSTANCE.tick();
	}

	/** An open window would keep the virtual machine alive after the game is gone. */
	@Inject(method = "close", at = @At("HEAD"))
	private void pandalib$inspectorShutdown(CallbackInfo info) {
		InspectorOverlay.INSTANCE.shutdown();
	}

	/** Using the inspector's window is not leaving the game, so it must not pause. */
	@Redirect(method = "pauseIfInactive", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/platform/Window;isFocused()Z"))
	private boolean pandalib$inspectorHasFocus(Window window) {
		return window.isFocused() || InspectorOverlay.INSTANCE.holdsFocus();
	}
}
