/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import javafx.event.ActionEvent;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A form, picker or confirmation shown over the page of a tab, the only thing it blocks: the other tabs and windows stay
 * usable, and it is dismissed when its tab shows another page. It doesn't wait for the user: what to do of the answer
 * is given to {@link #onResult}.
 *
 * @param <R> what the user gives
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class TabDialog<R> {

    private final SceneModel sceneModel;
    private final Label titleLabel = new Label();
    private final DialogPane dialogPane = new Pane();
    private final VBox root = new VBox(titleLabel, dialogPane);
    private final List<Consumer<R>> onResult = new ArrayList<>();
    private Function<ButtonType, R> resultConverter = _ -> null;
    private Runnable onHidden = () -> { };
    private R result;

    /**
     * @param title null for none
     */
    public TabDialog(SceneModel sceneModel, String title) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        titleLabel.getStyleClass().add("tab-dialog-title");
        titleLabel.setText(title);
        titleLabel.setVisible(title != null);
        titleLabel.setManaged(title != null);
        root.getStyleClass().add("tab-dialog");
        // not wider than the tab, nor filling it
        root.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        root.setMinSize(0, 0);
        VBox.setVgrow(dialogPane, Priority.ALWAYS);
    }

    public final DialogPane getDialogPane() {
        return dialogPane;
    }

    public final String getTitle() {
        return titleLabel.getText();
    }

    /**
     * What the user gives with each button, null for nothing.
     */
    public final void setResultConverter(Function<ButtonType, R> resultConverter) {
        this.resultConverter = resultConverter;
    }

    public final Function<ButtonType, R> getResultConverter() {
        return resultConverter;
    }

    /**
     * @param onHidden run once closed, whatever the reason
     */
    public final void setOnHidden(Runnable onHidden) {
        this.onHidden = onHidden;
    }

    /**
     * @param consumer given the result once closed, unless there is none, e.g. cancelled
     */
    public final TabDialog<R> onResult(Consumer<? super R> consumer) {
        onResult.add(consumer::accept);
        return this;
    }

    /**
     * What the user gave, null if nothing, or not yet.
     */
    public final R getResult() {
        return result;
    }

    public final TabDialog<R> show() {
        for (ButtonType buttonType : dialogPane.getButtonTypes()) {
            Button button = (Button) dialogPane.lookupButton(buttonType);
            if (button.isDefaultButton()) {
                button.getStyleClass().add("accent");
            }
            // as such, they would catch the keys typed anywhere in the window: see DialogLayer
            button.setDefaultButton(false);
            button.setCancelButton(false);
            // a filter consuming the event, e.g. for a value to fix, keeps the dialog open
            button.addEventHandler(ActionEvent.ACTION, event -> {
                if (!event.isConsumed()) {
                    close(resultConverter.apply(buttonType));
                }
            });
        }
        sceneModel.getDialogs().add(this);
        return this;
    }

    public final boolean isShowing() {
        return sceneModel.getDialogs().contains(this);
    }

    /**
     * Closes it with {@code value}, null for no result.
     */
    public final void close(R value) {
        if (!sceneModel.getDialogs().remove(this)) {
            return;
        }
        result = value;
        onHidden.run();
        if (value != null) {
            onResult.forEach(consumer -> consumer.accept(value));
        }
    }

    final Region root() {
        return root;
    }

    /**
     * The button of the Enter key, null if none.
     */
    final Button defaultButton() {
        return button(ButtonBar.ButtonData::isDefaultButton);
    }

    /**
     * The button of the Escape key, the only one if there is no cancel button, null if none.
     */
    final Button cancelButton() {
        Button cancel = button(ButtonBar.ButtonData::isCancelButton);
        return cancel == null && dialogPane.getButtonTypes().size() == 1 ? defaultButton() : cancel;
    }

    private Button button(Predicate<ButtonBar.ButtonData> kind) {
        return dialogPane.getButtonTypes().stream()
                .filter(buttonType -> kind.test(buttonType.getButtonData()))
                .map(dialogPane::lookupButton).map(Button.class::cast)
                .findFirst().orElse(null);
    }

    /**
     * A question to be answered with one of {@code answers}: the result, unless the user cancels.
     */
    public static TabDialog<ButtonType> question(SceneModel sceneModel, String question, String details, ButtonType... answers) {
        TabDialog<ButtonType> dialog = message(sceneModel, "confirmation", question, details);
        dialog.getDialogPane().getButtonTypes().setAll(answers);
        dialog.setResultConverter(answer -> answer.getButtonData().isCancelButton() ? null : answer);
        return dialog;
    }

    /**
     * Asks {@code question}, and runs {@code onYes} if the user agrees.
     */
    public static void confirm(SceneModel sceneModel, String question, Runnable onYes) {
        confirm(sceneModel, question, null, onYes);
    }

    /**
     * @param details shown under the question, null for none
     */
    public static void confirm(SceneModel sceneModel, String question, String details, Runnable onYes) {
        question(sceneModel, question, details, ButtonType.YES, ButtonType.NO).onResult(_ -> onYes.run()).show();
    }

    public static void error(SceneModel sceneModel, String message) {
        error(sceneModel, message, null);
    }

    /**
     * @param details shown under the message, null for none
     */
    public static void error(SceneModel sceneModel, String message, String details) {
        TabDialog<ButtonType> dialog = message(sceneModel, "error", message, details);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
        dialog.show();
    }

    private static TabDialog<ButtonType> message(SceneModel sceneModel, String styleClass, String message, String details) {
        TabDialog<ButtonType> dialog = new TabDialog<>(sceneModel, details == null ? null : message);
        dialog.getDialogPane().getStyleClass().addAll("alert", styleClass);
        dialog.getDialogPane().setContent(text(details == null ? message : details));
        return dialog;
    }

    private static Node text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setPrefWidth(480);
        // all its lines, wrapped
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    /**
     * A dialog pane of the size its parent gives it, showing its content, after the theme's icon if any, over its buttons: JavaFX's own resizes itself
     * at each layout for the window it expects around it, without which it switches between its preferred and minimum
     * heights. No header nor expandable content.
     */
    private static final class Pane extends DialogPane {

        private static final double ICON_MARGIN = 14;

        // a text wraps: its height depends on the width it gets
        @Override
        public Orientation getContentBias() {
            return Orientation.HORIZONTAL;
        }

        // the theme's icon, for a confirmation or an error
        private double iconWidth() {
            return getGraphic() == null ? 0 : ICON_MARGIN + snapSizeX(getGraphic().prefWidth(-1));
        }

        private double iconHeight() {
            return getGraphic() == null ? 0 : snapSizeY(getGraphic().prefHeight(-1)) + 2 * ICON_MARGIN;
        }

        private double buttonBarHeight(double width) {
            return buttonBar().map(bar -> snapSizeY(bar.prefHeight(width))).orElse(0.0);
        }

        private Optional<Node> buttonBar() {
            return getChildren().stream().filter(ButtonBar.class::isInstance).findFirst();
        }

        @Override
        protected double computePrefWidth(double height) {
            double content = getContent() == null ? 0 : snapSizeX(getContent().prefWidth(-1));
            double buttons = buttonBar().map(bar -> snapSizeX(bar.prefWidth(-1))).orElse(0.0);
            return snappedLeftInset() + Math.max(iconWidth() + content, buttons) + snappedRightInset();
        }

        @Override
        protected double computePrefHeight(double width) {
            double inner = (width < 0 ? prefWidth(-1) : width) - snappedLeftInset() - snappedRightInset();
            double content = getContent() == null ? 0 : snapSizeY(getContent().prefHeight(inner - iconWidth()));
            return snappedTopInset() + Math.max(iconHeight(), content) + buttonBarHeight(inner) + snappedBottomInset();
        }

        @Override
        protected void layoutChildren() {
            double x = snappedLeftInset();
            double y = snappedTopInset();
            double width = getWidth() - x - snappedRightInset();
            double buttonBarHeight = buttonBarHeight(width);
            double contentHeight = Math.max(0, getHeight() - y - snappedBottomInset() - buttonBarHeight);
            if (getGraphic() != null) {
                getGraphic().autosize();
                getGraphic().relocate(x + ICON_MARGIN, y + snapPositionY((contentHeight - getGraphic().prefHeight(-1)) / 2));
            }
            if (getContent() != null) {
                getContent().resizeRelocate(x + iconWidth(), y, width - iconWidth(), contentHeight);
            }
            buttonBar().ifPresent(bar -> bar.resizeRelocate(x, y + contentHeight, width, buttonBarHeight));
        }
    }
}
