package org.cyclops.clientdevbridge.mcadapter;

final class InputCoordinates {

    private InputCoordinates() {
    }

    static double guiCoordinate(double raw, int guiSize, int screenSize, boolean iconified) {
        if (iconified || guiSize <= 0 || screenSize <= 0 || !Double.isFinite(raw)) return -1;
        double coordinate = raw * guiSize / screenSize;
        return Double.isFinite(coordinate) ? coordinate : -1;
    }

}
