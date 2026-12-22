/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import java.util.List;
import java.util.Optional;

/**
 * A tab's page with the tab's {@link TabDialog}s over it, the last opened on top and the only one usable.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class DialogLayer extends StackPane {

    private final StackPane page = new StackPane();
    private final List<TabDialog<?>> dialogs;

    /**
     * @param sceneModel the tab's
     */
    public DialogLayer(SceneModel sceneModel) {
        dialogs = sceneModel.getDialogs();
        getChildren().add(page);
        // as long-lived as the tab
        sceneModel.getDialogs().addListener((ListChangeListener<TabDialog<?>>) _ -> refresh());
        // the tab selected again
        sceneProperty().addListener((_, _, scene) -> {
            if (scene != null) {
                focusTop();
            }
        });
        refresh();
    }

    /**
     * @param root the page's view, null for none
     */
    public void setPage(Node root) {
        page.getChildren().setAll(root == null ? List.of() : List.of(root));
    }

    private void refresh() {
        List<Node> shown = getChildren().stream().skip(1).toList();
        List<Node> layers = dialogs.stream().map(dialog -> shown.stream()
                .filter(layer -> ((StackPane) layer).getChildren().contains(dialog.root()))
                .findFirst().orElseGet(() -> layer(dialog))).toList();
        getChildren().removeAll(shown.stream().filter(layer -> !layers.contains(layer)).toList());
        getChildren().addAll(layers.stream().filter(layer -> !shown.contains(layer)).toList());
        // neither clicked nor reached with the Tab key
        getChildren().forEach(layer -> layer.setDisable(layer != getChildren().getLast()));
        focusTop();
    }

    private static Node layer(TabDialog<?> dialog) {
        StackPane layer = new StackPane(dialog.root());
        layer.getStyleClass().add("tab-dialog-layer");
        layer.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            Button button = event.getCode() == KeyCode.ENTER ? dialog.defaultButton() : event.getCode() == KeyCode.ESCAPE ? dialog.cancelButton() : null;
            // the button focused is the one the Enter key means
            if (event.getCode() == KeyCode.ENTER && event.getTarget() instanceof Button focused) {
                button = focused;
            }
            if (button != null) {
                button.fire();
                event.consume();
            }
        });
        return layer;
    }

    private void focusTop() {
        // once laid out: a control has no skin before
        Platform.runLater(() -> {
            if (!dialogs.isEmpty() && getScene() != null) {
                TabDialog<?> top = dialogs.getLast();
                Optional.ofNullable(top.getDialogPane().getContent()).flatMap(DialogLayer::firstFocusable)
                        .or(() -> Optional.ofNullable(top.defaultButton()))
                        .ifPresent(Node::requestFocus);
            }
        });
    }

    private static Optional<Node> firstFocusable(Node node) {
        if (!node.isVisible() || node.isDisabled()) {
            return Optional.empty();
        }
        if (node instanceof ScrollPane scrollPane) {
            return Optional.ofNullable(scrollPane.getContent()).flatMap(DialogLayer::firstFocusable);
        }
        if (node.isFocusTraversable()) {
            return Optional.of(node);
        }
        return node instanceof Parent parent
                ? parent.getChildrenUnmodifiable().stream().map(DialogLayer::firstFocusable).flatMap(Optional::stream).findFirst() : Optional.empty();
    }
}
