package org.cyclops.clientdevbridge.mcadapter.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.AbstractSliderButton;

@Mixin(AbstractSliderButton.class)
public interface SliderAccess {
    @Accessor("value") double cdb$value();
}
