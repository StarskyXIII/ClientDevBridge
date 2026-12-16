package org.cyclops.clientdevbridge.mcadapter;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.cyclops.clientdevbridge.Reference;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * NeoForge side of {@link IClientHooks}.
 *
 * @author rubensworks
 */
public class ClientHooksNeoForge implements IClientHooks {

    @Override
    public void registerClientTick(Runnable listener) {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> listener.run());
    }

    @Override
    public String getLoaderName() {
        return "neoforge";
    }

    @Override
    public String getModVersion() {
        return ModList.get().getModContainerById(Reference.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }

    @Override
    public List<String> getLoadedModIds() {
        return ModList.get().getMods().stream()
                .map(info -> info.getModId())
                .sorted()
                .toList();
    }

    @Override
    public Path getGameDir() {
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get();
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
