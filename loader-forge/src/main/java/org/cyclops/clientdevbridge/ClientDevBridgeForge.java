package org.cyclops.clientdevbridge;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.cyclops.clientdevbridge.mcadapter.ClientHooksForge;

@Mod(Reference.MOD_ID)
public class ClientDevBridgeForge {
    public ClientDevBridgeForge() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::onClientSetup);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ClientDevBridge.start(new ClientHooksForge()));
    }
}
