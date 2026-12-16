package org.cyclops.clientdevbridge;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Function;

/**
 * Reads the {@code clientdevbridge.*} settings that gate this dev-only mod.
 *
 * The bridge is inert unless {@link Reference#PROPERTY_ENABLED} is explicitly set to {@code true},
 * so that shipping the jar to a player can never open a socket.
 *
 * @author rubensworks
 */
public class BridgeConfig {

    private final boolean enabled;
    private final boolean evalEnabled;
    private final int port;
    private final java.nio.file.Path projectDir;
    private final boolean toastsEnabled;
    private final String session;

    public BridgeConfig(boolean enabled, boolean evalEnabled, int port, java.nio.file.Path projectDir) {
        this(enabled, evalEnabled, port, projectDir, false);
    }

    public BridgeConfig(boolean enabled, boolean evalEnabled, int port, java.nio.file.Path projectDir,
                        boolean toastsEnabled) {
        this(enabled, evalEnabled, port, projectDir, toastsEnabled, null);
    }

    private BridgeConfig(boolean enabled, boolean evalEnabled, int port, Path projectDir,
                         boolean toastsEnabled, String session) {
        this.enabled = enabled;
        this.evalEnabled = evalEnabled;
        this.port = port;
        this.projectDir = projectDir;
        this.toastsEnabled = toastsEnabled;
        this.session = session;
    }

    public static BridgeConfig fromSystemProperties() {
        return fromSettings(System::getProperty);
    }

    public static BridgeConfig load(Path gameDir) throws IOException {
        return load(gameDir, System::getProperty);
    }

    static BridgeConfig load(Path gameDir, Function<String, String> systemProperties) throws IOException {
        Path file = gameDir.resolve("clientdevbridge.properties");
        Properties fallback = new Properties();
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                fallback.load(reader);
            }
        }
        return fromSettings(name -> {
            String override = systemProperties.apply(name);
            return override == null ? fallback.getProperty(name) : override;
        });
    }

    private static BridgeConfig fromSettings(Function<String, String> settings) {
        return new BridgeConfig(
                Boolean.parseBoolean(settings.apply(Reference.PROPERTY_ENABLED)),
                Boolean.parseBoolean(settings.apply(Reference.PROPERTY_EVAL)),
                parsePort(settings.apply(Reference.PROPERTY_PORT)),
                parseProjectDir(settings.apply(Reference.PROPERTY_PROJECT_DIR)),
                Boolean.parseBoolean(settings.apply(Reference.PROPERTY_TOASTS)),
                settings.apply("clientdevbridge.session")
        );
    }

    public String getSession() {
        return this.session;
    }

    /**
     * The run directory is typically {@code <project>/loader-<loader>/runs/client}, so without an
     * explicit value the grandparent's parent is the best available guess.
     */
    static java.nio.file.Path parseProjectDir(String raw) {
        if (raw != null && !raw.isBlank()) {
            return java.nio.file.Paths.get(raw.trim()).toAbsolutePath().normalize();
        }
        return java.nio.file.Paths.get("").toAbsolutePath().normalize();
    }

    static int parsePort(String raw) {
        if (raw == null || raw.isBlank()) {
            return Reference.DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(raw.trim());
            if (port < 1 || port > 65535) {
                return Reference.DEFAULT_PORT;
            }
            return port;
        } catch (NumberFormatException e) {
            return Reference.DEFAULT_PORT;
        }
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public boolean isEvalEnabled() {
        return this.evalEnabled;
    }

    public int getPort() {
        return this.port;
    }

    /**
     * Whether toast popups are allowed to render. Off by default, for reproducible screenshots.
     */
    public boolean areToastsEnabled() {
        return this.toastsEnabled;
    }

    /**
     * The consumer project's root, used to resolve {@code clientdevbridge/templates/<name>}.
     */
    public java.nio.file.Path getProjectDir() {
        return this.projectDir;
    }

}
