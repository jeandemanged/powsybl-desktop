/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import atlantafx.base.controls.Tab;
import atlantafx.base.controls.TabLine;
import atlantafx.base.controls.TabSkin;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

/**
 * Lets the tabs of a {@link TabLine} be dragged among them, to another window or outside any, which the control only
 * allows for the first.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class TabDrag {

    private TabDrag() {
    }

    /**
     * @param dropped called with a tab and the place on the screen where it is released
     */
    public static void install(TabLine tabLine, BiConsumer<Tab, Point2D> dropped) {
        AtomicReference<Tab> dragged = new AtomicReference<>();
        DragGesture.install(tabLine, event -> {
            dragged.set(tabAt(tabLine, event));
            return dragged.get() != null;
        }, true, place -> dropped.accept(dragged.get(), place));
    }

    /**
     * The tab under the mouse, null if none.
     */
    public static Tab tabAt(TabLine tabLine, MouseEvent event) {
        for (Node node = event.getPickResult().getIntersectedNode(); node != null && node != tabLine; node = node.getParent()) {
            if (node instanceof TabSkin skin) {
                return tabLine.getTabs().get(skins(tabLine).indexOf(skin));
            }
        }
        return null;
    }

    // in the order of the tabs
    private static List<TabSkin> skins(TabLine tabLine) {
        return tabLine.lookupAll(".tab").stream()
                .filter(TabSkin.class::isInstance).map(TabSkin.class::cast)
                .sorted((skin1, skin2) -> Double.compare(skin1.getLayoutX(), skin2.getLayoutX()))
                .toList();
    }

    /**
     * Whether something dropped at this place of the screen falls in {@code window}.
     */
    public static boolean isDropWindow(Window window, double screenX, double screenY) {
        return DragGesture.isDropWindow(window, screenX, screenY);
    }

    /**
     * The index a tab dropped at this place of the screen takes: among the tabs if over them, else last.
     */
    public static int dropIndex(TabLine tabLine, Point2D place) {
        Bounds bounds = tabLine.localToScreen(tabLine.getBoundsInLocal());
        if (bounds == null || !bounds.contains(place)) {
            return tabLine.getTabs().size();
        }
        return (int) skins(tabLine).stream()
                .map(skin -> skin.localToScreen(skin.getBoundsInLocal()))
                .filter(tab -> tab.getCenterX() < place.getX())
                .count();
    }
}
