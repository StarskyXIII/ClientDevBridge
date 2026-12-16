package org.cyclops.clientdevbridge;

import org.cyclops.clientdevbridge.protocol.Dispatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Registers companion RPC handlers with the bridge dispatcher. */
public final class BridgeExtensions {

    private static final List<Consumer<Dispatcher>> EXTENSIONS = new ArrayList<>();
    private static Dispatcher dispatcher;

    private BridgeExtensions() {
    }

    public static synchronized void register(Consumer<Dispatcher> extension) {
        Objects.requireNonNull(extension);
        if (dispatcher != null) {
            extension.accept(dispatcher);
        }
        EXTENSIONS.add(extension);
    }

    public static synchronized void attach(Dispatcher newDispatcher) {
        dispatcher = newDispatcher;
        for (Consumer<Dispatcher> extension : List.copyOf(EXTENSIONS)) {
            extension.accept(newDispatcher);
        }
    }

}
