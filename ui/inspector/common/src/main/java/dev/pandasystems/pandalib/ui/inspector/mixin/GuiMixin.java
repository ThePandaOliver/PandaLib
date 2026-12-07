package dev.pandasystems.pandalib.ui.inspector.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Draws the inspector over everything else of the GUI, just before the cursor is chosen. */
@Mixin(Gui.class)
public class GuiMixin {
	@Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;applyCursor(Lcom/mojang/blaze3d/platform/Window;)V"))
	private void pandalib$drawInspector(GuiGraphicsExtractor graphics, Window window) {
		InspectorOverlay.INSTANCE.render(graphics);
		graphics.applyCursor(window);
	}
}
