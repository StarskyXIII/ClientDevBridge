package org.cyclops.clientdevbridge.mcadapter;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.common.MinecraftForge;
import org.cyclops.clientdevbridge.Reference;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    @Override
    public Path getGameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    @Override
    public Map<String, LoadedMod> getLoadedMods() {
        Map<String, LoadedMod> mods = new LinkedHashMap<>();
        ModList.get().getMods().forEach(info -> {
            Path path = Optional.ofNullable(info.getOwningFile())
                    .map(owner -> owner.getFile())
                    .map(file -> file.getFilePath())
                    .filter(candidate -> candidate.getFileSystem() == FileSystems.getDefault())
                    .orElse(null);
            mods.put(info.getModId(), new LoadedMod(info.getVersion().toString(), path));
        });
        return mods;
    }
}
