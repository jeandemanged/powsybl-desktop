/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.study;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.study.Study;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.DialogLayer;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class SaveStudyDialogTest extends AbstractHeadlessApplicationTest {

    private final Network ieee14 = IeeeCdfNetworkFactory.create14();
    private final Network ieee9 = IeeeCdfNetworkFactory.create9();
    private final AtomicReference<TabDialog<SaveStudyDialog.Choice>> dialog = new AtomicReference<>();
    private final SceneModel sceneModel = new SceneModel(new MainModel());
    private DialogPane dialogPane;

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new DialogLayer(sceneModel), 700, 700));
        stage.show();
    }

    private void open() {
        interact(() -> dialog.set(SaveStudyDialog.show(sceneModel, List.of(ieee14, ieee9))));
        dialogPane = lookup(".dialog-pane").queryAs(DialogPane.class);
    }

    // the data group's buttons come first, then the networks group's
    private Button button(String text, int group) {
        HBox header = ((VBox) dialogPane.getContent()).getChildren().stream()
                .filter(HBox.class::isInstance).map(HBox.class::cast).toList().get(group);
        return header.getChildren().stream()
                .filter(node -> node instanceof Button button && text.equals(button.getText()))
                .map(Button.class::cast).findFirst().orElseThrow();
    }

    private Node saveButton() {
        return dialogPane.getButtonTypes().stream()
                .filter(type -> type.getButtonData() == ButtonBar.ButtonData.OK_DONE)
                .map(dialogPane::lookupButton)
                .findFirst().orElseThrow();
    }

    @Test
    void savesEverythingByDefault() {
        open();
        interact(() -> ((Button) saveButton()).fire());
        WaitForAsyncUtils.waitForFxEvents();

        SaveStudyDialog.Choice saved = dialog.get().getResult();
        assertEquals(List.of(ieee14, ieee9), saved.networks());
        assertEquals(EnumSet.allOf(Study.Part.class), saved.parts());
    }

    @Test
    void noneAndAllButtonsSelectEachGroup() {
        open();
        interact(() -> button("None", 0).fire());
        interact(() -> button("None", 1).fire());
        assertTrue(saveButton().isDisabled());

        interact(() -> button("All", 1).fire());
        assertFalse(saveButton().isDisabled());
        interact(() -> ((Button) saveButton()).fire());
        WaitForAsyncUtils.waitForFxEvents();

        SaveStudyDialog.Choice saved = dialog.get().getResult();
        assertEquals(List.of(ieee14, ieee9), saved.networks());
        assertTrue(saved.parts().isEmpty());
    }

    @Test
    void cancelSavesNothing() {
        open();
        interact(() -> ((Button) dialogPane.lookupButton(ButtonType.CANCEL)).fire());
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(dialog.get().isShowing());
        assertNull(dialog.get().getResult());
    }
}
