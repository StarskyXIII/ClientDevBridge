package org.cyclops.clientdevbridge.mcadapter;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldControlTest {

    @Test
    void requestsServerShutdownBeforeClientDisconnectCanWaitForIt() {
        List<String> events = new ArrayList<>();
        WorldControl.leave(() -> events.add("close connection"), () -> events.add("request server shutdown"),
                () -> events.add("disconnect client"));
        assertEquals(List.of("close connection", "request server shutdown", "disconnect client"), events);
    }

}
