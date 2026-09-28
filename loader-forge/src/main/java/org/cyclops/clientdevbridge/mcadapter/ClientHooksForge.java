package org.cyclops.clientdevbridge.mcadapter;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.common.MinecraftForge;
import org.cyclops.clientdevbridge.Reference;
import java.util.List;

public class ClientHooksForge implements IClientHooks {
    @Override
    public void registerClientTick(Runnable listener) {
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) listener.run();
        });
    }

    @Override
    public String getLoaderName() { return "forge"; }

    @Override
    public String getModVersion() {
        return ModList.get().getModContainerById(Reference.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
    }

    @Override
    public List<String> getLoadedModIds() {
        return ModList.get().getMods().stream().map(info -> info.getModId()).sorted().toList();
    }
}
