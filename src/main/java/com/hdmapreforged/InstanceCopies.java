package com.hdmapreforged;

/** Instances whose template copies a place on the map (the map version's copies): their tiles as that place's. */
final class InstanceCopies {
    /** The place's tile for a template tile ({@code x y plane}), or null when no known copy holds it. */
    static int[] place(int x, int y, int plane) {
        return shift(x, y, plane, true);
    }

    /** The template tile for a tile of a copied place, or null when no known copy holds it: what the game draws there. */
    static int[] template(int x, int y, int plane) {
        return shift(x, y, plane, false);
    }

    static int[] shift(int x, int y, int plane, boolean toPlace) {
        for (var c : RouteFiles.tables().copies) {
            int ox = toPlace ? 0 : c[4], oy = toPlace ? 0 : c[5];
            if (x >= c[0] - ox && y >= c[1] - oy && x <= c[2] - ox && y <= c[3] - oy) {
                return new int[]{toPlace ? x - c[4] : x + c[4], toPlace ? y - c[5] : y + c[5], plane};
            }
        }
        return null;
    }
}
