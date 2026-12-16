package org.cyclops.clientdevbridge.mcadapter;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.cyclops.clientdevbridge.Reference;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fabric side of {@link IClientHooks}.
 *
 * @author rubensworks
 */
public class ClientHooksFabric implements IClientHooks {

    @Override
    public void registerClientTick(Runnable listener) {
        ClientTickEvents.END_CLIENT_TICK.register(client -> listener.run());
    }

    @Override
    public String getLoaderName() {
        return "fabric";
    }

    @Override
    public String getModVersion() {
        return FabricLoader.getInstance()
                .getModContainer(Reference.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    @Override
    public List<String> getLoadedModIds() {
        return FabricLoader.getInstance().getAllMods().stream()
                .map(ModContainer::getMetadata)
                .map(metadata -> metadata.getId())
                .sorted()
                .toList();
    }

    @Override
    public Path getGameDir() {
        return FabricLoader.getInstance().getGameDir();
    }

    @Override
    public Map<String, LoadedMod> getLoadedMods() {
        Map<String, LoadedMod> mods = new LinkedHashMap<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            var metadata = mod.getMetadata();
            var origin = mod.getOrigin();
            Path path = origin.getKind() == net.fabricmc.loader.api.metadata.ModOrigin.Kind.PATH
                    ? origin.getPaths().getFirst() : null;
            mods.put(metadata.getId(), new LoadedMod(metadata.getVersion().getFriendlyString(), path));
        }
        return mods;
    }

}
