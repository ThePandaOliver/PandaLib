package dev.pandasystems.pandalib.ui.inspector.mixin;

import dev.pandasystems.pandalib.ui.inspector.swing.AwtBootstrap;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs before the static initializer of {@code Main} makes AWT headless. */
@Mixin(Main.class)
public class MainMixin {
	// Not required: without it the inspector only falls back to its in-game panel
	@Inject(method = "<clinit>", at = @At("HEAD"), require = 0)
	private static void pandalib$keepAwtUsable(CallbackInfo info) {
		try {
			AwtBootstrap.beforeMain();
		} catch (Throwable t) {
			// Even a class that fails to load here must not stop the game from starting
			System.err.println("[PandaLib inspector] Could not prepare AWT: " + t);
		}
	}
}
