package org.cyclops.clientdevbridge.mcadapter;

import org.cyclops.clientdevbridge.protocol.RpcException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NativeInputTest {

    @Test
    void releasesTheAttemptedChordInReverseOrderEvenWhenPressFails() {
        List<Integer> events = new ArrayList<>();
        assertThrows(IllegalStateException.class, () -> NativeInput.dispatchChord(new int[] { 340, 65, 66 }, () -> true,
                key -> {
                    events.add(key);
                    if (key == 65) {
                        throw new IllegalStateException();
                    }
                }, key -> events.add(-key)));
        assertEquals(List.of(340, 65, -65, -340), events);
    }

    @Test
    void stopsTypingBeforeTheNextCodePointWhenTheScreenChanges() {
        List<Integer> typed = new ArrayList<>();
        assertEquals(-32001, assertThrows(RpcException.class,
                () -> NativeInput.dispatchText("😀AB", typed::isEmpty, typed::add)).getCode());
        assertEquals(List.of(0x1F600), typed);
    }

    @Test
    void stopsPressingAndReleasesOnlyDispatchedKeysWhenTheScreenChanges() {
        List<Integer> events = new ArrayList<>();
        assertEquals(-32001, assertThrows(RpcException.class,
                () -> NativeInput.dispatchChord(new int[] { 340, 65, 66 }, () -> events.size() < 2,
                        events::add, key -> events.add(-key))).getCode());
        assertEquals(List.of(340, 65, -65, -340), events);
    }

    @Test
    void refusesToDragAnInactiveWindow() {
        assertEquals(-32001, assertThrows(RpcException.class,
                () -> NativeInput.requireActiveForDrag(false)).getCode());
    }

    @Test
    void rejectsNonFiniteAndOutsideCoordinates() {
        Geometry.requireOnScreen(9.5, 0, "gui", 10, 10);
        for (double x : new double[] { Double.NaN, Double.POSITIVE_INFINITY, -1, 10 }) {
            assertEquals(-32602, assertThrows(RpcException.class,
                    () -> Geometry.requireOnScreen(x, 0, "gui", 10, 10)).getCode());
        }
    }

}
