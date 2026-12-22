/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import javafx.event.ActionEvent;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class TabDialogTest extends AbstractHeadlessApplicationTest {

    private final SceneModel sceneModel = new SceneModel(new MainModel());
    private final Button pageButton = new Button("page");
    private final List<String> results = new ArrayList<>();
    private final AtomicInteger hidden = new AtomicInteger();

    @Override
    public void start(Stage stage) {
        DialogLayer layer = new DialogLayer(sceneModel);
        layer.setPage(pageButton);
        stage.setScene(new Scene(layer, 600, 400));
        stage.show();
    }

    // asks for a text
    private TabDialog<String> show(TextField field) {
        TabDialog<String> dialog = new TabDialog<>(sceneModel, "title");
        dialog.getDialogPane().setContent(field);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(button -> button == ButtonType.OK ? field.getText() : null);
        dialog.setOnHidden(hidden::incrementAndGet);
        interact(() -> dialog.onResult(results::add).show());
        WaitForAsyncUtils.waitForFxEvents();
        return dialog;
    }

    @Test
    void blocksThePageUntilConfirmedWithTheEnterKey() {
        TextField field = new TextField();
        TabDialog<String> dialog = show(field);
        assertTrue(pageButton.isDisabled());
        assertTrue(field.isFocused());

        write("answer").type(KeyCode.ENTER);

        assertEquals(List.of("answer"), results);
        assertEquals("answer", dialog.getResult());
        assertEquals(1, hidden.get());
        assertFalse(dialog.isShowing());
        assertFalse(pageButton.isDisabled());
    }

    @Test
    void escapeCancels() {
        TabDialog<String> dialog = show(new TextField("answer"));

        type(KeyCode.ESCAPE);

        assertFalse(dialog.isShowing());
        assertNull(dialog.getResult());
        assertEquals(List.of(), results);
        assertEquals(1, hidden.get());
    }

    // e.g. a value which can't be read
    @Test
    void staysOpenWhenItsButtonRefuses() {
        TabDialog<String> dialog = show(new TextField("answer"));
        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        interact(() -> ok.addEventFilter(ActionEvent.ACTION, ActionEvent::consume));

        clickOn(ok);

        assertTrue(dialog.isShowing());
        assertEquals(List.of(), results);
    }

    // JavaFX's dialog pane alternates between two heights when it has no window of its own
    @Test
    void keepsItsPlaceWhenLaidOutAgain() {
        TextArea area = new TextArea();
        TabDialog<String> dialog = new TabDialog<>(sceneModel, "title");
        dialog.getDialogPane().setContent(area);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
        interact(dialog::show);
        Bounds shown = dialog.root().getBoundsInParent();
        assertTrue(area.getHeight() >= area.prefHeight(-1), "height " + area.getHeight());

        for (int i = 0; i < 4; i++) {
            interact(() -> {
                area.requestLayout();
                dialog.getDialogPane().requestLayout();
            });
            assertEquals(shown, dialog.root().getBoundsInParent());
        }
    }

    // e.g. a terminal picked for a form
    @Test
    void theLastOpenedIsTheOneUsable() {
        TextField lowerField = new TextField("lower");
        TabDialog<String> lower = show(lowerField);
        TextField upperField = new TextField("upper");
        TabDialog<String> upper = show(upperField);
        assertTrue(lowerField.isDisabled());
        assertTrue(upperField.isFocused());

        type(KeyCode.ENTER);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(upper.isShowing());
        assertTrue(lower.isShowing());
        assertTrue(lowerField.isFocused());
        type(KeyCode.ENTER);

        assertEquals(List.of("upper", "lower"), results);
    }

    @Test
    void anErrorClosesWithEscape() {
        interact(() -> TabDialog.error(sceneModel, "failed"));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(1, sceneModel.getDialogs().size());

        type(KeyCode.ESCAPE);

        assertEquals(0, sceneModel.getDialogs().size());
    }

    @Test
    void theIconIsBesideTheWholeTextAndCenteredOnIt() {
        for (String message : List.of("failed", "a text long enough to wrap ".repeat(12) + "\nand another")) {
            interact(() -> TabDialog.error(sceneModel, message));
            DialogPane pane = lookup(".dialog-pane").query();
            Node icon = pane.getGraphic();
            Label text = (Label) pane.getContent();
            assertNotNull(icon);
            assertTrue(icon.getBoundsInParent().getMaxX() <= text.getBoundsInParent().getMinX());
            assertEquals(icon.getBoundsInParent().getCenterY(), text.getBoundsInParent().getCenterY(), 1);
            assertTrue(text.getHeight() >= text.prefHeight(text.getWidth()), "text cut");
            interact(sceneModel::dismissDialogs);
        }
    }

    @Test
    void confirmRunsOnlyOnceAgreed() {
        AtomicInteger runs = new AtomicInteger();
        interact(() -> TabDialog.confirm(sceneModel, "sure?", runs::incrementAndGet));
        WaitForAsyncUtils.waitForFxEvents();
        type(KeyCode.ESCAPE);
        assertEquals(0, runs.get());

        interact(() -> TabDialog.confirm(sceneModel, "sure?", runs::incrementAndGet));
        WaitForAsyncUtils.waitForFxEvents();
        type(KeyCode.ENTER);
        assertEquals(1, runs.get());
    }
}
