package org.cyclops.clientdevbridge.mcadapter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InputCoordinateTest {

    @Test
    void convertsScreenCoordinatesAndReportsUnavailableDimensions() {
        assertEquals(-5, InputCoordinates.guiCoordinate(-10, 640, 1280, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(Double.NaN, 640, 1280, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(Double.POSITIVE_INFINITY, 640, 1280, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(Double.MAX_VALUE, 640, 1280, false));
        assertEquals(25, InputCoordinates.guiCoordinate(50, 100, 200, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(0, 100, 0, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(50, 0, 200, false));
        assertEquals(-1, InputCoordinates.guiCoordinate(50, 100, 200, true));
    }

}
