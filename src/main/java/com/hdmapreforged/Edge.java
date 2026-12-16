package com.hdmapreforged;

import lombok.*;

/** A non-walking jump in the route graph; costs in half game ticks. */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
final class Edge {
    enum Kind {
        STAIRS,
        ENTRANCE,
        TELEPORT,
        TRANSPORT,
        SHIP,
        BOARD,
        DISEMBARK,
        HOUSE,
        /** A step on foot the ground has but a gate shuts below its needs (an invisible barrier): part of the walk. */
        WALK
    }

    static final int ANYWHERE = -1;

    /** {@code withFrom}: the same from another start. */
    @With
    final int from;
    final int to;
    final Kind kind;
    final String name, detail;
    /** As the search weighs it: {@link #time} plus any extra the player asked for. */
    @With(AccessLevel.PRIVATE)
    final int cost;
    final int time;
    final String category;
    /** The parts of its texts ({@link Route.Said}): its step's. */
    @With
    final Route.Said said;

    Edge(int from, int to, Kind kind, String name, String detail, int cost) {
        this(from, to, kind, name, detail, cost, null);
    }

    Edge(int from, int to, Kind kind, String name, String detail, int cost, String category) {
        this(from, to, kind, name, detail, Math.max(1, cost), Math.max(1, cost), category, Route.Said.NONE);
    }

    /** With {@code said}, its detail what that says. */
    Edge saying(Route.Said said) {
        return new Edge(from, to, kind, name, said.text(), cost, time, category, said);
    }

    /** Heavier in the search only ("only use a teleport when it saves at least 10 tiles"). */
    Edge weighed(int extra) {
        return extra == 0 ? this : withCost(Math.max(0, cost + extra));
    }
}
