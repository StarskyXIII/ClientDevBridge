package org.cyclops.clientdevbridge.mcadapter.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import org.cyclops.clientdevbridge.mcadapter.NativeInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InputConstants.class)
abstract class HeldKeyMixin {

    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void clientdevbridge$keyDown(long window, int key, CallbackInfoReturnable<Boolean> result) {
        Boolean state = NativeInput.keyState(key);
        if (state != null) {
            result.setReturnValue(state);
        }
    }

}
