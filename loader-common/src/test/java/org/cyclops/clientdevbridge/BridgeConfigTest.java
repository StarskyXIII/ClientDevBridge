package org.cyclops.clientdevbridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gate that keeps this dev-only mod inert everywhere else.
 *
 * @author rubensworks
 */
class BridgeConfigTest {

    @Test
    void isDisabledUnlessExplicitlyEnabled() {
        // The whole safety story rests on this default.
        assertEquals(false, new BridgeConfig(false, false, 1, null).isEnabled());
    }

    @Test
    void fallsBackToTheDefaultPortForAnythingUnusable() {
        assertEquals(Reference.DEFAULT_PORT, BridgeConfig.parsePort(null));
        assertEquals(Reference.DEFAULT_PORT, BridgeConfig.parsePort(""));
        assertEquals(Reference.DEFAULT_PORT, BridgeConfig.parsePort("not a port"));
        assertEquals(Reference.DEFAULT_PORT, BridgeConfig.parsePort("0"));
        assertEquals(Reference.DEFAULT_PORT, BridgeConfig.parsePort("70000"));
    }

    @Test
    void usesFileValuesWhereSystemPropertiesAreAbsent(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir)
            throws java.io.IOException {
        java.nio.file.Files.writeString(gameDir.resolve("clientdevbridge.properties"),
                "clientdevbridge.enabled=true\nclientdevbridge.port=30000\nclientdevbridge.session=file\n");
        BridgeConfig config = BridgeConfig.load(gameDir, name -> java.util.Map.of(
                "clientdevbridge.enabled", "false",
                "clientdevbridge.session", "system").get(name));
        assertEquals(false, config.isEnabled());
        assertEquals(30000, config.getPort());
        assertEquals("system", config.getSession());
        assertTrue(BridgeConfig.load(gameDir, name -> null).isEnabled());
    }

    @Test
    void acceptsAValidPort() {
        assertEquals(30000, BridgeConfig.parsePort(" 30000 "));
    }

    @Test
    void resolvesTheProjectDirectoryToAnAbsolutePath() {
        assertTrue(BridgeConfig.parseProjectDir("/tmp/../tmp/project").isAbsolute());
        assertEquals(java.nio.file.Path.of("/tmp/project").toAbsolutePath(),
                BridgeConfig.parseProjectDir("/tmp/../tmp/project"));
        assertTrue(BridgeConfig.parseProjectDir(null).isAbsolute());
    }

}
