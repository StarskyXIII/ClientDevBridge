package org.cyclops.clientdevbridge;

import org.cyclops.clientdevbridge.protocol.Dispatcher;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeExtensionsTest {

    @Test
    void appliesRegistrationsBeforeAndAfterConstruction() {
        BridgeExtensions.register(dispatcher -> dispatcher.register("test.early",
                raw -> CompletableFuture.completedFuture(null)));
        Dispatcher dispatcher = new Dispatcher();
        assertTrue(dispatcher.getMethods().contains("test.early"));
        BridgeExtensions.register(active -> active.register("test.late",
                raw -> CompletableFuture.completedFuture(null)));
        assertTrue(dispatcher.getMethods().contains("test.late"));
    }

}
