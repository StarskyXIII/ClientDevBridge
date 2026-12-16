package org.cyclops.clientdevbridge.mcadapter.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.cyclops.clientdevbridge.mcadapter.ClientThread;
import org.cyclops.clientdevbridge.mcadapter.FrameCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render(FJZ)V", at = @At("HEAD"))
    private void cdb$beginFrame(float partialTick, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        ClientThread.beginFrame();
    }

    @Inject(method = "render(FJZ)V", at = @At("RETURN"))
    private void cdb$endFrame(float partialTick, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        FrameCapture.onFrameRendered();
        ClientThread.endFrame();
    }
}
