package org.cyclops.clientdevbridge.mcadapter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InputCoordinateTest {

    @Test
    void scalesFiniteCoordinatesIncludingPositionsOutsideTheWindow() {
        assertEquals(100, InputControl.guiCoordinate(200, 640, 1280));
        assertEquals(-5, InputControl.guiCoordinate(-10, 640, 1280));
    }

    @Test
    void returnsUnavailableForZeroDimensionsAndNonFinitePositions() {
        assertEquals(-1, InputControl.guiCoordinate(0, 640, 0));
        assertEquals(-1, InputControl.guiCoordinate(10, 0, 1280));
        assertEquals(-1, InputControl.guiCoordinate(Double.NaN, 640, 1280));
        assertEquals(-1, InputControl.guiCoordinate(Double.POSITIVE_INFINITY, 640, 1280));
        assertEquals(-1, InputControl.guiCoordinate(Double.MAX_VALUE, 640, 1280));
    }
}
