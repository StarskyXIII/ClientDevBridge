package org.cyclops.clientdevbridge.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.cyclops.clientdevbridge.mcadapter.FrameCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class RenderedFrameMixin {

    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("RETURN"))
    private void clientdevbridge$frameRendered(CallbackInfo info) {
        FrameCapture.onFrameRendered();
    }

}
