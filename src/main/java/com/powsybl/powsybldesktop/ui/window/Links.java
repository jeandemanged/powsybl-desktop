/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.ui.controls.FullRowMenuItems;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.MenuItem;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseEvent;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Makes everything leading to a page behave as a web browser's links: a click opens it in the current tab, a Ctrl or
 * middle click in a background tab, a Shift click in a new window; a right-click offers the last two, and dragging it
 * opens it where it is dropped.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class Links {

    private Links() {
    }

    /**
     * A link in a table, a form or a text.
     */
    public static Hyperlink create(String text, Consumer<OpenTarget> open) {
        Hyperlink link = new Hyperlink(text);
        link.getStyleClass().add("container-link");
        install(link, open);
        return link;
    }

    /**
     * Makes {@code node} a link: a button, a hyperlink, or any other node (e.g. a menu entry's content).
     */
    public static void install(Node node, Consumer<OpenTarget> open) {
        if (node instanceof ButtonBase button) {
            button.setOnAction(_ -> open.accept(OpenTarget.CURRENT_TAB));
        }
        // a button doesn't fire its action for these
        node.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            OpenTarget target = targetOf(event);
            boolean alreadyHandled = target == OpenTarget.CURRENT_TAB && node instanceof ButtonBase;
            if (target != null && event.isStillSincePress() && !alreadyHandled) {
                open.accept(target);
                event.consume();
            }
        });
        installContextMenu(node, open);
        installDrag(node, open);
    }

    private static void installDrag(Node node, Consumer<OpenTarget> open) {
        DragGesture.install(node, place -> open.accept(OpenTarget.dropAt(place.getX(), place.getY())));
    }

    private static void installContextMenu(Node node, Consumer<OpenTarget> open) {
        node.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED, event -> {
            ContextMenu menu = new ContextMenu();
            menu.getItems().setAll(menuItems(open));
            menu.setAutoHide(true);
            menu.show(node, event.getScreenX(), event.getScreenY());
            event.consume();
        });
    }

    /**
     * Makes a menu entry a link: its content, as entries don't tell which mouse button or key was held.
     */
    public static CustomMenuItem menuItem(CustomMenuItem item, Runnable hideMenu, Consumer<OpenTarget> open) {
        Node content = item.getContent();
        AtomicReference<OpenTarget> clicked = new AtomicReference<>(OpenTarget.CURRENT_TAB);
        content.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            OpenTarget target = targetOf(event);
            if (target == null) {
                // a right-click opens the link's menu, not the page
                event.consume();
            } else {
                clicked.set(target);
            }
        });
        item.setOnAction(_ -> open.accept(clicked.getAndSet(OpenTarget.CURRENT_TAB)));
        Consumer<OpenTarget> hideThenOpen = target -> {
            hideMenu.run();
            open.accept(target);
        };
        installContextMenu(content, hideThenOpen);
        installDrag(content, hideThenOpen);
        return item;
    }

    /**
     * An entry of a context menu or of a submenu leading to a page.
     */
    public static MenuItem menuItem(String text, Consumer<OpenTarget> open) {
        CustomMenuItem item = FullRowMenuItems.create(text, null);
        // its content is what is shown
        item.setText(text);
        return menuItem(item, () -> hideMenuOf(item), open);
    }

    private static void hideMenuOf(MenuItem item) {
        MenuItem topLevel = item;
        while (topLevel.getParentMenu() != null) {
            topLevel = topLevel.getParentMenu();
        }
        if (topLevel.getParentPopup() != null) {
            topLevel.getParentPopup().hide();
        }
    }

    /**
     * Where a click opens a page, null if it doesn't.
     */
    public static OpenTarget targetOf(MouseEvent event) {
        return switch (event.getButton()) {
            case PRIMARY -> targetOf(event.isShortcutDown(), event.isShiftDown());
            case MIDDLE -> OpenTarget.BACKGROUND_TAB;
            default -> null;
        };
    }

    private static OpenTarget targetOf(boolean shortcutDown, boolean shiftDown) {
        if (shortcutDown) {
            return OpenTarget.BACKGROUND_TAB;
        }
        return shiftDown ? OpenTarget.NEW_WINDOW : OpenTarget.CURRENT_TAB;
    }

    /**
     * The entries of a link's context menu.
     */
    public static List<MenuItem> menuItems(Consumer<OpenTarget> open) {
        MenuItem newTab = new MenuItem(Messages.get("browser.link.openInNewTab"));
        newTab.setOnAction(_ -> open.accept(OpenTarget.BACKGROUND_TAB));
        MenuItem newWindow = new MenuItem(Messages.get("browser.link.openInNewWindow"));
        newWindow.setOnAction(_ -> open.accept(OpenTarget.NEW_WINDOW));
        return List.of(newTab, newWindow);
    }
}
