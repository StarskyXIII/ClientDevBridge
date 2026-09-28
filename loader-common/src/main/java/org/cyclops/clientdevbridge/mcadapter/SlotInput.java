package org.cyclops.clientdevbridge.mcadapter;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.cyclops.clientdevbridge.mcadapter.mixin.ContainerScreenAccess;
import org.cyclops.clientdevbridge.protocol.RpcException;

public class SlotInput {
    public static void perform(AbstractContainerScreen<?> screen, Slot slot, int slotId, int button, String type) {
        ClickType click = switch (type) {
            case "pickup" -> ClickType.PICKUP;
            case "quick_move" -> ClickType.QUICK_MOVE;
            case "swap" -> ClickType.SWAP;
            case "clone" -> ClickType.CLONE;
            case "throw" -> ClickType.THROW;
            case "quick_craft" -> ClickType.QUICK_CRAFT;
            case "pickup_all" -> ClickType.PICKUP_ALL;
            default -> throw RpcException.invalidParams("Unknown click type '" + type + "'.");
        };
        ((ContainerScreenAccess) screen).cdb$slotClicked(slot, slotId, button, click);
    }
}
