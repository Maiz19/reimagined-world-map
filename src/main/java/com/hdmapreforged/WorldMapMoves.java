package com.hdmapreforged;

import java.util.*;
import java.util.function.*;
import lombok.*;
import net.runelite.api.coords.*;

/**
 * Where the game's world map draws part of the game elsewhere (the Kalphite Lair beside the desert caves,
 * floor 2 as floor 0): turns drawn coordinates into the game's own. Also where it draws the floors above a part
 * flat on the ground floor (Keldagrim's houses). From the map version's world map moves.
 */
class WorldMapMoves {
    /**
     * A part listed (map id, x y width height, dx dy floor, floors): every one in the file's order, the ones drawn where
     * they are with floors drawn flat too, for {@link #floorsDrawnFlat}; {@link RouteTables#moves} those drawn elsewhere.
     */
    static class Move {
        int map, x, y, width, height, dx, dy, plane, planes;
    }

    /** The last move that fits: whole map squares are listed before zones, so a zone's (finer) wins, as in the game. */
    static Move last(Predicate<Move> fits) {
        return last(RouteFiles.tables().moves, fits);
    }

    static Move last(List<Move> moves, Predicate<Move> fits) {
        for (int i = moves.size() - 1; i >= 0; i--) {
            var move = moves.get(i);
            if (fits.test(move)) {
                return move;
            }
        }
        return null;
    }

    static WorldPoint toWorld(int mapId, WorldPoint drawn) {
        return apply(last(move -> move.map == mapId && inside(move, drawn.getX(), drawn.getY())), drawn);
    }

    /** As the map of everything draws them: a moved part is drawn where its own map draws it. */
    static WorldPoint fromDrawnAnywhere(WorldPoint drawn) {
        return apply(last(move -> inside(move, drawn.getX(), drawn.getY())), drawn);
    }

    static WorldPoint apply(Move found, WorldPoint drawn) {
        return found == null ? drawn : new WorldPoint(drawn.getX() + found.dx, drawn.getY() + found.dy,
            Math.min(3, found.plane + Math.min(drawn.getPlane(), found.planes - 1)));
    }

    /** Whether map {@code mapId} draws a moved part of the game at this spot (the Dagannoth Kings' lair). */
    static boolean covers(int mapId, int x, int y) {
        return last(move -> move.map == mapId && inside(move, x, y)) != null;
    }

    @RequiredArgsConstructor
    static class Drawn {
        final int map;
        final WorldPoint point;
    }

    static WorldPoint toDrawn(int mapId, WorldPoint game) {
        Move found = last(move -> move.map == mapId && moves(move, game));
        return found == null ? null : drawnBy(found, game);
    }

    static Drawn drawn(WorldPoint game) {
        Move found = last(move -> moves(move, game));
        return found == null ? null : new Drawn(found.map, drawnBy(found, game));
    }

    static boolean moves(Move move, WorldPoint game) {
        int floor = game.getPlane() - move.plane;
        return inside(move, game.getX() - move.dx, game.getY() - move.dy) && floor >= 0 && floor < move.planes;
    }

    static boolean inside(Move move, int x, int y) {
        return x >= move.x && x < move.x + move.width && y >= move.y && y < move.y + move.height;
    }

    static WorldPoint drawnBy(Move move, WorldPoint game) {
        return new WorldPoint(game.getX() - move.dx, game.getY() - move.dy, game.getPlane() - move.plane);
    }

    /**
     * How many floors a map draws flat on a drawn spot, as the game's own map does (Keldagrim's houses, the God Wars
     * boss rooms' three floors): 1 where only the floor drawn there shows, every other floor there being another place.
     * The map of everything draws each part as the part's own map does: ask with that map's id.
     */
    static int floorsDrawnFlat(int mapId, int x, int y) {
        Move found = last(RouteFiles.tables().allMoves, move -> move.map == mapId && inside(move, x, y));
        return found == null ? 1 : found.planes;
    }
}
