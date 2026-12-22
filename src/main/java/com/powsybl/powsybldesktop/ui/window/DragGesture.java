/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.utils.Messages;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Lets a link be dragged to where its page is to open: a window, for a new tab of it, or outside any, for a new window;
 * a label following the mouse tells which. Released back over the link, it is a click.
 * <p>
 * A plain mouse drag rather than a drag and drop gesture: outside the application, or over a part of it not accepting
 * the drop, the platform shows a "forbidden" cursor although releasing there opens a new window.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class DragGesture {

    private static final double THRESHOLD = 10;
    private static final double HINT_OFFSET = 14;

    private final Node node;
    private final Predicate<MouseEvent> starts;
    private final boolean dropsOnItself;
    private final Consumer<Point2D> dropped;
    // created by the first drag: a window, too slow for each link of the cells of a table
    private Label hint;
    private Popup popup;
    // on the scene rather than the node: the gesture leaves it
    private final EventHandler<MouseEvent> draggedFilter = this::onDragged;
    private final EventHandler<MouseEvent> releasedFilter = this::onReleased;
    private Scene scene;
    private Point2D pressed;
    private boolean dragging;

    private DragGesture(Node node, Predicate<MouseEvent> starts, boolean dropsOnItself, Consumer<Point2D> dropped) {
        this.node = node;
        this.starts = starts;
        this.dropsOnItself = dropsOnItself;
        this.dropped = dropped;
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, this::onPressed);
    }

    /**
     * @param dropped called with the place on the screen where {@code node} is released
     */
    static void install(Node node, Consumer<Point2D> dropped) {
        install(node, _ -> true, false, dropped);
    }

    /**
     * @param starts        whether what is pressed can be dragged
     * @param dropsOnItself whether being released back over {@code node} is a drop too, rather than a click
     */
    static void install(Node node, Predicate<MouseEvent> starts, boolean dropsOnItself, Consumer<Point2D> dropped) {
        new DragGesture(node, starts, dropsOnItself, dropped);
    }

    private void createPopup() {
        hint = new Label();
        hint.getStyleClass().add("drag-to-open-hint");
        // a Popup doesn't inherit its owner's stylesheets
        hint.getStylesheets().add(Objects.requireNonNull(DragGesture.class.getResource("/com/powsybl/powsybldesktop/styles.css")).toExternalForm());
        popup = new Popup();
        popup.getContent().add(hint);
    }

    private void onPressed(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY && node.getScene() != null && !isOnArrow(event) && starts.test(event)) {
            stop();
            dragging = false;
            pressed = new Point2D(event.getScreenX(), event.getScreenY());
            scene = node.getScene();
            scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, draggedFilter);
            scene.addEventFilter(MouseEvent.MOUSE_RELEASED, releasedFilter);
        }
    }

    // a split menu button's arrow opens its menu
    private boolean isOnArrow(MouseEvent event) {
        for (Node hit = event.getPickResult().getIntersectedNode(); hit != null && hit != node; hit = hit.getParent()) {
            if (hit.getStyleClass().contains("arrow-button")) {
                return true;
            }
        }
        return false;
    }

    private void onDragged(MouseEvent event) {
        if (!dragging && pressed.distance(event.getScreenX(), event.getScreenY()) < THRESHOLD) {
            return;
        }
        dragging = true;
        if (popup == null) {
            createPopup();
        }
        boolean overWindow = Window.getWindows().stream().anyMatch(window -> isDropWindow(window, event.getScreenX(), event.getScreenY()));
        hint.setText(Messages.get(overWindow ? "browser.link.newTab" : "browser.link.newWindow"));
        if (isOverNode(event)) {
            popup.hide();
        } else {
            popup.show(node, event.getScreenX() + HINT_OFFSET, event.getScreenY() + HINT_OFFSET);
        }
        event.consume();
    }

    /**
     * Whether something dropped at this place of the screen falls in {@code window}.
     */
    static boolean isDropWindow(Window window, double screenX, double screenY) {
        return window instanceof Stage stage && stage.isShowing() && !stage.isIconified()
                && new BoundingBox(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()).contains(screenX, screenY);
    }

    private void onReleased(MouseEvent event) {
        stop();
        if (popup != null) {
            popup.hide();
        }
        if (dragging && (dropsOnItself || !isOverNode(event))) {
            // released away from the button, which would otherwise stay armed
            if (node instanceof ButtonBase button) {
                button.disarm();
            }
            event.consume();
            dropped.accept(new Point2D(event.getScreenX(), event.getScreenY()));
        }
    }

    private boolean isOverNode(MouseEvent event) {
        return node.contains(node.screenToLocal(event.getScreenX(), event.getScreenY()));
    }

    private void stop() {
        if (scene != null) {
            scene.removeEventFilter(MouseEvent.MOUSE_DRAGGED, draggedFilter);
            scene.removeEventFilter(MouseEvent.MOUSE_RELEASED, releasedFilter);
            scene = null;
        }
    }
}
