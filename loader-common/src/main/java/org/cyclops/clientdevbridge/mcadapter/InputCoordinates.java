package org.cyclops.clientdevbridge.mcadapter;

final class InputCoordinates {

    private InputCoordinates() {
    }

    static double guiCoordinate(double raw, int guiSize, int screenSize, boolean iconified) {
        return iconified || guiSize <= 0 || screenSize <= 0 ? -1 : raw * guiSize / screenSize;
    }

}
