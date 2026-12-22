/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.navigation.Route;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TabPane;

import java.util.List;
import java.util.Optional;

/**
 * Makes a page's own tabs part of the history: selecting one is an entry, which Back returns to.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class InnerTabs {

    private final TabPane tabPane;
    // selecting the tab of the route being shown is not the user's doing
    private boolean showing;

    private InnerTabs(TabPane tabPane, SceneModel sceneModel) {
        this.tabPane = tabPane;
        tabPane.getSelectionModel().selectedIndexProperty().addListener((_, _, index) -> {
            Route current = sceneModel.getHistory().getCurrent();
            if (!showing && index.intValue() >= 0 && current != null) {
                sceneModel.record(sceneModel.routes().innerTab(current, index.intValue()));
            }
        });
    }

    /**
     * The tabs of the page {@code root}, empty if it has none.
     */
    public static Optional<InnerTabs> of(Node root, SceneModel sceneModel) {
        return find(root).map(tabPane -> new InnerTabs(tabPane, sceneModel));
    }

    private static Optional<TabPane> find(Node node) {
        return switch (node) {
            case TabPane tabPane -> Optional.of(tabPane);
            // its items are only its children once it has a skin
            case SplitPane splitPane -> first(splitPane.getItems());
            case Parent parent -> first(parent.getChildrenUnmodifiable());
            case null, default -> Optional.empty();
        };
    }

    private static Optional<TabPane> first(List<Node> nodes) {
        return nodes.stream().map(InnerTabs::find).flatMap(Optional::stream).findFirst();
    }

    public void select(int index) {
        showing = true;
        try {
            tabPane.getSelectionModel().select(Math.min(index, tabPane.getTabs().size() - 1));
        } finally {
            showing = false;
        }
    }
}
