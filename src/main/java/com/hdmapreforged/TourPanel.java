package com.hdmapreforged;

import static com.hdmapreforged.PoiType.t;
import static com.hdmapreforged.SearchResults.*;
import static com.hdmapreforged.Tour.*;
import static java.awt.BorderLayout.*;
import static javax.swing.Box.*;
import static net.runelite.client.ui.ColorScheme.*;

import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import lombok.*;
import net.runelite.api.coords.*;
import net.runelite.client.ui.*;

/** The "Custom routes" panel, where the search results show: pick, name, order and run the player's routes. Swing thread. */
@RequiredArgsConstructor
final class TourPanel {
    interface Actions {
        List<Tour> tours();

        String editingName();

        void save(List<Tour> tours, String editing);

        void runTour(Tour tour);

        /**
         * Saves the fastest order if the stops are unchanged, then runs {@code done} even on failure or cancel. With
         * {@code everything}, as if the player had every teleport, transport, level and quest in the game.
         */
        void fastestOrder(Tour tour, boolean everything, Runnable done);

        /** A short message to the player. */
        default void toast(String text) {
        }

        /** Puts text on the clipboard; whether it could (another program may hold the clipboard). */
        default boolean copy(String text) {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
                return true;
            } catch (IllegalStateException e) {
                return false;
            }
        }

        /** The clipboard's text, or null. */
        default String paste() {
            try {
                var held = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
                return held != null && held.isDataFlavorSupported(DataFlavor.stringFlavor)
                    ? (String) held.getTransferData(DataFlavor.stringFlavor) : null;
            } catch (UnsupportedFlavorException | IOException | IllegalStateException e) {
                return null;
            }
        }

        default void cancelOrder() {
        }

        String runningTour();

        void clearRoute();
    }

    final Actions actions;
    final Consumer<IntFunction<JComponent>> show;
    final Consumer<WorldPoint> focus;
    @Getter
    boolean open;
    /** While the fastest order is worked out; {@link #orderings} counts runs, so a cancelled one ends nothing. */
    boolean ordering;
    int orderings;

    final String back;

    void toggle() {
        if (open) {
            close();
        } else {
            open = true;
            refresh();
        }
    }

    void close() {
        open = false;
        cancelOrder();
        show.accept(null);
    }

    void cancelOrder() {
        if (ordering) {
            ordering = false;
            orderings++;
            actions.cancelOrder();
        }
    }

    void refresh() {
        if (open) {
            show.accept(this::section);
        }
    }

    JComponent section(int width) {
        var panel = column();
        var tours = new ArrayList<Tour>(actions.tours());
        var current = named(tours, actions.editingName());

        if (back != null) {
            panel.add(tip(link(back, this::close, width), t("tpBack")));
            panel.add(createVerticalStrut(4));
        }

        // A route name may come from text pasted in (Import): shown as written, never as HTML.
        var which = plainChoices(new JComboBox<String>(tours.stream().map(t -> t.name).toArray(String[]::new)));
        which.setSelectedItem(current.name);
        which.addActionListener(e -> {
            Object chosen = which.getSelectedItem();
            if (chosen != null && !chosen.equals(current.name)) {
                cancelOrder();
                save(tours, chosen.toString());
            }
        });
        int wide = Math.max(100, width - 60);
        which.setMaximumSize(new Dimension(wide, which.getPreferredSize().height));
        panel.add(row(which, button("New", () -> {
            if (tours.size() < MAX_TOURS) {
                var name = unique(tours, "Route " + (tours.size() + 1));
                tours.add(new Tour(name, new ArrayList<>()));
                save(tours, name);
            }
        })));
        var running = actions.runningTour();
        var name = new JTextField(current.name, 14);
        name.setToolTipText(current.name.equals(running) ? "Stop the route to rename it" : t("tourName"));
        BigWindow.typable(name);
        boolean[] deleted = {false};
        Runnable rename = () -> {
            if (deleted[0]) {
                return;
            }
            var typed = name.getText().trim();
            // On the routes as saved now (a stop added meanwhile stays); once renamed none has the old name, so Enter and
            // the focus going after it save once.
            var all = new ArrayList<Tour>(actions.tours());
            var was = all.stream().filter(t -> t.name.equals(current.name)).findFirst().orElse(null);
            if (was == null && all.isEmpty() && current.stops.isEmpty()) {
                // None saved yet: the empty route shown is saved under the name typed.
                all.add(current);
                was = current;
            }
            // Not while this route runs: the focus may go only as Run builds the panel again.
            if (!typed.isEmpty() && !typed.equals(current.name) && was != null
                && !current.name.equals(actions.runningTour())) {
                var others = new ArrayList<Tour>(all);
                others.remove(was);
                var unique = unique(others, typed);
                all.set(all.indexOf(was), was.renamed(unique));
                // A click on New or another route that took the focus keeps that one edited.
                var editing = actions.editingName();
                save(all, editing.equals(current.name) ? unique : editing);
            }
        };
        name.addActionListener(e -> rename.run());
        // Clicking elsewhere (the map, another field, closing the map) keeps the typed name too, not only Enter.
        name.addFocusListener(new FocusAdapter() {
            public void focusLost(FocusEvent e) {
                SwingUtilities.invokeLater(rename);
            }
        });
        // The fastest order's answer and the running route find their route by name: renaming meanwhile would drop it.
        name.setEnabled(!ordering && !current.name.equals(running));
        name.setMaximumSize(new Dimension(wide, name.getPreferredSize().height));
        JButton delete = button("Delete", () -> {
            deleted[0] = true;
            tours.remove(current);
            save(tours, tours.isEmpty() ? "My route" : tours.get(0).name);
        });
        // Not while the fastest order is worked out; moving or removing stops neither.
        delete.setEnabled(!ordering);
        add(panel, 4, row(name, delete));
        panel.add(createVerticalStrut(8));

        if (current.stops.isEmpty()) {
            panel.add(text(t("tourEmpty"), LIGHT_GRAY_COLOR, width));
        }
        for (int i = 0; i < current.stops.size(); i++) {
            int at = i;
            var stop = current.stops.get(i);
            var line = panel(new BorderLayout(4, 0));
            var label = (i + 1) + ". " + stop.name;
            line.add(current.repeats(i) ? tip(text(label, MEDIUM_GRAY_COLOR, width - 114), t("tourRepeat"))
                : stop.isKind() ? text(label, Color.WHITE, width - 114)
                : link(label, () -> focus.accept(stop.point), width - 114), CENTER);
            var moves = panel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
            JButton lock = small("", () -> {
                current.stops.set(at, stop.locked(!stop.locked));
                save(tours, current.name);
            }, t(stop.locked ? "tourLocked" : "tourLock"), true);
            lock.setIcon(padlock(stop.locked));
            moves.add(lock);
            moves.add(small("↑", () -> move(tours, current, at, -1), "Earlier", i > 0));
            moves.add(small("↓", () -> move(tours, current, at, 1), "Later", i < current.stops.size() - 1));
            moves.add(small("✕", () -> {
                current.stops.remove(at);
                save(tours, current.name);
            }, "Remove this stop", true));
            line.add(moves, EAST);
            panel.add(capped(line));
            panel.add(createVerticalStrut(2));
        }
        var go = row();
        if (running != null) {
            go.add(button("Stop " + running, () -> {
                actions.clearRoute();
                refresh();
            }));
        } else if (!current.stops.isEmpty()) {
            go.add(button("Run", () -> {
                actions.runTour(current);
                refresh();
            }));
        }
        if (current.stops.size() > 1) {
            go.add(createHorizontalStrut(4));
            var loop = new JCheckBox("Loop", current.loop);
            loop.setOpaque(false);
            loop.setToolTipText(t("tourLoop"));
            loop.addActionListener(e -> {
                tours.set(tours.indexOf(current), current.looping(loop.isSelected()));
                save(tours, current.name);
            });
            go.add(loop);
        }
        add(panel, 8, go);
        if (current.stops.size() > 1) {
            JButton withItems = button(ordering ? "Working it out…" : t("tpOrder"), () -> order(current, false));
            withItems.setEnabled(!ordering);
            JButton fastest = button("Order fastest", () -> order(current, true));
            fastest.setEnabled(!ordering);
            add(panel, 4, row(tip(withItems, t("tourOrderItems")), tip(fastest, t("tourOrderAll"))));
        }
        JButton export = choice("Export", what -> {
            item(what, "This route", () -> copy(share(List.of(current)), "\"" + current.name + "\""));
            item(what, "All routes", () -> copy(share(tours), tours.size() + " routes"));
        });
        export.setEnabled(!current.stops.isEmpty());
        JButton doImport = button("Import", () -> importRoutes(tours));
        doImport.setEnabled(!ordering);
        add(panel, 4, row(tip(export, t("tourExport")), tip(doImport, t("tourImport"))));

        if (!current.avoid.isEmpty()) {
            add(panel, 8, tip(text("Leaves out:", LIGHT_GRAY_COLOR, width), t("tourLeavesOut")));
            for (var avoided : new ArrayList<>(current.avoid)) {
                var line = panel(new BorderLayout(4, 0));
                line.add(text(describe(avoided), Color.WHITE, width - 40), CENTER);
                line.add(small("✕", () -> {
                    current.avoid.remove(avoided);
                    save(tours, current.name);
                }, t("tourUseAgain"), true), EAST);
                panel.add(capped(line));
            }
        }
        return panel;
    }

    void order(Tour current, boolean everything) {
        ordering = true;
        int run = ++orderings;
        refresh();
        actions.fastestOrder(current, everything, () -> {
            if (run == orderings) {
                ordering = false;
                refresh();
            }
        });
    }

    void copy(String text, String what) {
        actions.toast(actions.copy(text) ? t("copied", what) : t("copyFailed"));
    }

    /** Adds the routes with stops on the clipboard, each under a name not taken; the last added is the one edited. */
    void importRoutes(List<Tour> tours) {
        var found = decode(actions.paste());
        found.removeIf(t -> t.stops.isEmpty());
        if (found.isEmpty()) {
            actions.toast(t("importNone"));
            return;
        }
        String last = null;
        int added = 0;
        for (var t : found) {
            if (tours.size() >= MAX_TOURS) {
                break;
            }
            last = unique(tours, t.name);
            tours.add(t.renamed(last));
            added++;
        }
        if (last != null) {
            save(tours, last);
        }
        actions.toast(added < found.size() ? t("importSome", MAX_TOURS, added, found.size())
            : added == 1 ? t("imported", last) : t("importedMany", added));
    }

    /** The menu last opened under a button; a test reads it, as a menu shows only under a shown button. */
    JPopupMenu lastMenu;

    /** A button that opens a menu of choices under itself, filled by {@code choices} when clicked. */
    JButton choice(String text, Consumer<JPopupMenu> choices) {
        var made = new JButton[1];
        made[0] = button(text, () -> {
            var menu = new JPopupMenu();
            choices.accept(menu);
            lastMenu = menu;
            if (made[0].isShowing()) {
                menu.show(made[0], 0, made[0].getHeight());
            }
        });
        return made[0];
    }

    void move(List<Tour> tours, Tour tour, int at, int by) {
        int to = at + by;
        if (to < 0 || to >= tour.stops.size()) {
            return;
        }
        tour.stops.add(to, tour.stops.remove(at));
        save(tours, tour.name);
    }

    void save(List<Tour> tours, String editing) {
        actions.save(tours, editing);
        refresh();
    }

    /** A row of {@code parts}, 4 pixels apart. */
    static JPanel row(JComponent... parts) {
        var row = panel(null);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        for (var part : parts) {
            if (row.getComponentCount() > 0) {
                row.add(createHorizontalStrut(4));
            }
            row.add(part);
        }
        return row;
    }

    /** Enabled when {@code usable} and not while the fastest order is worked out. */
    JButton small(String text, Runnable action, String tip, boolean usable) {
        var button = tip(button(text, action), tip);
        button.setMargin(new Insets(0, 4, 0, 4));
        button.setEnabled(usable && !ordering);
        return button;
    }

    /** A padlock, shut (white) for a locked stop, open (grey) for one the order may move. */
    static Icon padlock(boolean shut) {
        return new ImageIcon(PoiIcons.sprite(10, 15, 1, g -> {
            g.setColor(shut ? Color.WHITE : ColorScheme.MEDIUM_GRAY_COLOR);
            // The shackle, lifted out of the body when open.
            PoiIcons.glyph(g, shut ? "LOCKED" : "UNLOCKED", 0, 0);
        }));
    }

    static JLabel text(String text, Color color, int width) {
        return SearchResults.text(text, color, false, Math.max(60, width));
    }

    static JLabel link(String text, Runnable action, int width) {
        return clickable(tip(text(text, LINK, width), "Show on the map"), action, false);
    }
}
