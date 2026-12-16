package org.cyclops.clientdevbridge.handler;

import com.google.gson.JsonObject;
import org.cyclops.clientdevbridge.BridgeConfig;
import org.cyclops.clientdevbridge.mcadapter.ClientState;
import org.cyclops.clientdevbridge.mcadapter.ClientThread;
import org.cyclops.clientdevbridge.mcadapter.IClientHooks;
import org.cyclops.clientdevbridge.protocol.Dispatcher;
import org.cyclops.clientdevbridge.protocol.Json;
import org.cyclops.clientdevbridge.protocol.Params;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class IdentityHandler {

    private static final List<String> CAPABILITIES = List.of("input.native", "input.modifiers", "input.chord",
            "capture.afterFrame", "guard.window", "identity", "extensions");

    private IdentityHandler() {
    }

    public static void register(Dispatcher dispatcher, BridgeConfig config, IClientHooks hooks) {
        dispatcher.register("bridge.identity", raw -> {
            boolean hashes = new Params(raw).getBoolean("hashes", false);
            return ClientThread.submit(ClientState::isLoaded)
                    .thenApplyAsync(ready -> payload(config, hooks.getGameDir(), hooks.getLoaderName(),
                            ClientState.minecraftVersion(), ready, hooks.getLoadedMods(), hashes));
        });
    }

    public static void addHelloFields(JsonObject hello, BridgeConfig config, Path gameDir) {
        addProcessFields(hello, config, gameDir);
        hello.add("capabilities", Json.arrayOfStrings(CAPABILITIES));
    }

    private static void addProcessFields(JsonObject result, BridgeConfig config, Path gameDir) {
        result.addProperty("session", config.getSession());
        result.addProperty("pid", ProcessHandle.current().pid());
        result.addProperty("gameDir", gameDir.toAbsolutePath().normalize().toString());
    }

    static JsonObject payload(BridgeConfig config, Path gameDir, String loader, String minecraftVersion,
                              boolean ready, Map<String, IClientHooks.LoadedMod> mods, boolean hashes) {
        JsonObject result = Json.object();
        addProcessFields(result, config, gameDir);
        result.addProperty("loader", loader);
        result.addProperty("mcVersion", minecraftVersion);
        result.addProperty("java", System.getProperty("java.version"));
        result.addProperty("locale", Locale.getDefault().toLanguageTag());
        result.addProperty("ready", ready);
        JsonObject entries = Json.object();
        mods.forEach((id, mod) -> {
            Path origin = mod.path();
            Path path = origin == null || origin.getFileSystem() != FileSystems.getDefault()
                    || origin.toString().isBlank() ? null : origin.toAbsolutePath().normalize();
            JsonObject entry = Json.object();
            entry.addProperty("version", mod.version());
            entry.addProperty("path", path == null ? null : path.toString());
            if (hashes && path != null) {
                String hash = modHash(gameDir, path);
                if (hash != null) {
                    entry.addProperty("sha256", hash);
                }
            }
            entries.add(id, entry);
        });
        result.add("mods", entries);
        return result;
    }

    private static String modHash(Path gameDir, Path path) {
        try {
            Path mods = gameDir.toRealPath().resolve("mods");
            Path file = path.toRealPath();
            if (file == null || !file.startsWith(mods) || !Files.isRegularFile(file)) {
                return null;
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = new DigestInputStream(Files.newInputStream(file), digest)) {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            return null;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

}
