package org.cyclops.clientdevbridge.mcadapter.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.cyclops.clientdevbridge.mcadapter.Keys;
import org.cyclops.clientdevbridge.mcadapter.NativeInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
abstract class ScreenModifiersMixin {

    @Inject(method = "hasShiftDown", at = @At("HEAD"), cancellable = true)
    private static void clientdevbridge$shift(CallbackInfoReturnable<Boolean> result) {
        clientdevbridge$modifier(Keys.MOD_SHIFT, result);
    }

    @Inject(method = "hasControlDown", at = @At("HEAD"), cancellable = true)
    private static void clientdevbridge$control(CallbackInfoReturnable<Boolean> result) {
        clientdevbridge$modifier(Keys.MOD_CONTROL, result);
    }

    @Inject(method = "hasAltDown", at = @At("HEAD"), cancellable = true)
    private static void clientdevbridge$alt(CallbackInfoReturnable<Boolean> result) {
        clientdevbridge$modifier(Keys.MOD_ALT, result);
    }

    private static void clientdevbridge$modifier(int bit, CallbackInfoReturnable<Boolean> result) {
        Boolean state = NativeInput.modifierState(bit);
        if (state != null) {
            result.setReturnValue(state);
        }
    }

}
