package org.cyclops.clientdevbridge.mcadapter.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public interface MouseAccess {
    @Accessor("xpos") void cdb$setX(double x);
    @Accessor("ypos") void cdb$setY(double y);
    @Invoker("onMove") void cdb$move(long window, double x, double y);
    @Invoker("onPress") void cdb$press(long window, int button, int action, int modifiers);
    @Invoker("onScroll") void cdb$scroll(long window, double x, double y);
}
