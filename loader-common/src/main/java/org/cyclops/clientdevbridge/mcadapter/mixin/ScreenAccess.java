package org.cyclops.clientdevbridge.mcadapter.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Renderable;
import java.util.List;

@Mixin(Screen.class)
public interface ScreenAccess {
    @Accessor("renderables") List<Renderable> cdb$renderables();
}
