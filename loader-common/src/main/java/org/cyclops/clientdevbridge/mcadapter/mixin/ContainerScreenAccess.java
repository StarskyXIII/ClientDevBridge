package org.cyclops.clientdevbridge.mcadapter.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ClickType;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
    @Accessor("leftPos") int cdb$leftPos();
    @Accessor("topPos") int cdb$topPos();
    @Accessor("imageWidth") int cdb$imageWidth();
    @Accessor("imageHeight") int cdb$imageHeight();
    @Accessor("hoveredSlot") Slot cdb$hoveredSlot();
    @Invoker("slotClicked") void cdb$slotClicked(Slot slot, int id, int button, ClickType type);
}
