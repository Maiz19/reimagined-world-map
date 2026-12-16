package com.hdmapreforged;

import java.util.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.*;
import net.runelite.api.widgets.Widget;
import net.runelite.client.eventbus.*;

/**
 * The route's next fairy ring in the ring's travel log, as Shortest Path shows its own: its code in green, scrolled to.
 * Only the log's look changes; nothing is dialled or clicked.
 */
@RequiredArgsConstructor
final class FairyRingLog {
    static final int GREEN = 0x00FF00;
    final RouteFeature routes;
    boolean open;
    /** The code scrolled to since the log opened, the scroll set for it, and whether it is still held (not the user's). */
    String scrolledTo;
    int scrolledY;
    boolean holding;

    /** The codes of the route's first fairy ring step, in the order dialled; empty without one. */
    static List<String> codes(Route route) {
        return (route == null ? List.<Route.Step>of() : route.steps).stream().map(step -> step.said.codes)
            .filter(Objects::nonNull).findFirst().orElse(List.of());
    }

    @Subscribe
    public void onWidgetLoaded(WidgetLoaded event) {
        if (event.getGroupId() == InterfaceID.FAIRYRINGS_LOG) {
            open = true;
            scrolledTo = null;
        }
    }

    @Subscribe
    public void onWidgetClosed(WidgetClosed event) {
        open &= event.getGroupId() != InterfaceID.FAIRYRINGS_LOG;
    }

    /**
     * Every frame while the log is open, as Shortest Path does: the game draws its list again (on opening, by its search
     * box's timer, on searching and sorting) with its own colours, and puts back the scroll it keeps itself (the top,
     * or where the user scrolled). So the scroll goes to the code again each time the list was drawn anew, until the user
     * scrolls; again for another code or when the log opens again.
     */
    @Subscribe
    public void onGameStateChanged(GameStateChanged event) {
        if (event.getGameState() != GameState.LOGGED_IN) {
            open = false;
            scrolledTo = null;
        }
    }

    @Subscribe
    public void onPostClientTick(PostClientTick event) {
        List<String> codes = open ? codes(routes.shown) : List.of();
        if (codes.isEmpty()) {
            return;
        }
        var client = routes.client;
        var contents = client.getWidget(InterfaceID.FairyringsLog.CONTENTS);
        Widget[] rows = contents == null ? null : contents.getDynamicChildren();
        // None green: drawn anew since the last frame, with the game's scroll.
        boolean drawn = rows == null || Arrays.stream(rows).noneMatch(row -> row != null && row.getTextColor() == GREEN);
        boolean sameCode = codes.get(0).equals(scrolledTo);
        if (!drawn && sameCode) {
            if (contents.getScrollY() != scrolledY) {
                holding = false;
            }
            return;
        }
        // Favourites' codes in green too; the list scrolls to the first code's row.
        var faves = client.getWidget(InterfaceID.FairyringsLog.FAVES);
        mark(faves == null ? null : faves.getStaticChildren(), codes);
        var first = mark(rows, codes);
        if (first == null) {
            return;
        }
        if (!sameCode) {
            scrolledTo = codes.get(0);
            holding = drawn = true;
        }
        if (!holding || !drawn) {
            return;
        }
        // No client script for the scrollbar's thumb: reviewers flag running them.
        contents.setScrollY(Math.max(0, Math.min(first.getRelativeY(), contents.getScrollHeight() - contents.getHeight())));
        contents.revalidateScroll();
        // As the client keeps it: a scroll it changed after is the user's.
        scrolledY = contents.getScrollY();
    }

    /** Colours the codes among these widgets green; the first code's widget, or null. */
    static Widget mark(Widget[] widgets, List<String> codes) {
        Widget first = null;
        for (var widget : widgets == null ? new Widget[0] : widgets) {
            // The game writes the codes spaced out: "B K R".
            int at = widget == null ? -1 : codes.indexOf(String.valueOf(widget.getText()).replace(" ", ""));
            if (at >= 0) {
                widget.setTextColor(GREEN);
                first = at == 0 ? widget : first;
            }
        }
        return first;
    }
}
