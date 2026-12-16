package org.cyclops.clientdevbridge.handler;

import com.google.gson.JsonObject;
import org.cyclops.clientdevbridge.BridgeConfig;
import org.cyclops.clientdevbridge.mcadapter.IClientHooks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdentityHandlerTest {

    @TempDir
    Path gameDir;

    @Test
    void omitsPathAndHashForMissingBlankAndVirtualOrigins() throws Exception {
        Path archive = this.gameDir.resolve("virtual.jar");
        try (var zip = FileSystems.newFileSystem(archive, Map.of("create", "true"))) {
            var mods = Map.of("missing", new IClientHooks.LoadedMod("1", null),
                    "blank", new IClientHooks.LoadedMod("1", Path.of("")),
                    "virtual", new IClientHooks.LoadedMod("1", zip.getPath("/mod.jar")));
            BridgeConfig config = new BridgeConfig(true, false, 25599, this.gameDir);
            JsonObject entries = IdentityHandler.payload(config, this.gameDir, "neoforge", "1.21.1",
                    true, mods, true).getAsJsonObject("mods");
            for (String id : mods.keySet()) {
                JsonObject entry = entries.getAsJsonObject(id);
                assertTrue(entry.get("path").isJsonNull(), id);
                assertFalse(entry.has("sha256"), id);
            }
        }
    }

    @Test
    void exposesProcessIdentityAndHashesOnlyModFilesOnRequest() throws Exception {
        Path file = Files.createDirectory(this.gameDir.resolve("mods")).resolve("test.jar");
        Files.writeString(file, "test");
        Path outside = Files.writeString(this.gameDir.resolve("outside.jar"), "test");
        Files.writeString(this.gameDir.resolve("clientdevbridge.properties"), "clientdevbridge.session=fixture");
        BridgeConfig config = BridgeConfig.load(this.gameDir);
        var mods = Map.of("test", new IClientHooks.LoadedMod("1", file),
                "outside", new IClientHooks.LoadedMod("2", outside));

        JsonObject result = IdentityHandler.payload(config, this.gameDir, "fabric", "1.21.1", true, mods, true);
        assertEquals(Set.of("session", "pid", "gameDir", "java", "locale", "loader", "mcVersion", "ready", "mods"),
                result.keySet());
        assertTrue(result.get("ready").getAsBoolean());
        JsonObject entries = result.getAsJsonObject("mods");
        assertEquals("9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
                entries.getAsJsonObject("test").get("sha256").getAsString());
        assertFalse(entries.getAsJsonObject("outside").has("sha256"));
        assertFalse(IdentityHandler.payload(config, this.gameDir, "fabric", "1.21.1", true, mods, false)
                .getAsJsonObject("mods").getAsJsonObject("test").has("sha256"));

        JsonObject hello = new JsonObject();
        IdentityHandler.addHelloFields(hello, config, this.gameDir);
        for (String field : Set.of("session", "pid", "gameDir")) {
            assertEquals(result.get(field), hello.get(field));
        }
        assertEquals(7, hello.getAsJsonArray("capabilities").size());
    }

}
