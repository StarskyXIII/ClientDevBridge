package org.cyclops.clientdevbridge.mcadapter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InputCoordinateTest {

    @Test
    void convertsScreenCoordinatesAndReportsUnavailableDimensions() {
        assertEquals(25, InputCoordinates.guiCoordinate(50, 100, 200, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(0, 100, 0, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(50, 0, 200, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(50, 100, 200, true));
    }

}
