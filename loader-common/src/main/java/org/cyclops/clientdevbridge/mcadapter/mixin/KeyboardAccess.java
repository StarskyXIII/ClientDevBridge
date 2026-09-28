package org.cyclops.clientdevbridge.mcadapter.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.KeyboardHandler;

@Mixin(KeyboardHandler.class)
public interface KeyboardAccess {
    @Invoker("charTyped") void cdb$type(long window, int point, int modifiers);
}
