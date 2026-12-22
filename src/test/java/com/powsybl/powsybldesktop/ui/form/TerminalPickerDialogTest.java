/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.form;

import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.Terminal;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.DialogLayer;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class TerminalPickerDialogTest extends AbstractHeadlessApplicationTest {

    private final Network network = EurostagTutorialExample1Factory.create();
    private final MainModel mainModel = new MainModel();
    private SceneModel sceneModel;

    @Override
    public void start(Stage stage) {
        mainModel.addNetwork(network);
        sceneModel = new SceneModel(mainModel);
        stage.setScene(new Scene(new DialogLayer(sceneModel), 600, 400));
        stage.show();
    }

    // what is done with the terminal edits the network, which another tab may have a computation running on
    @Test
    void confirmsNothingWhileTheNetworkIsBusy() {
        interact(() -> {
            TabDialog<Terminal> dialog = TerminalPickerDialog.show(sceneModel);
            Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
            assertTrue(okButton.isDisabled());
            ChoiceBox<Terminal> terminals = from(dialog.getDialogPane()).lookup(".choice-box").query();
            terminals.setValue(network.getLoad("LOAD").getTerminal());
            assertFalse(okButton.isDisabled());

            Runnable release = mainModel.markBusy(network);
            assertTrue(okButton.isDisabled());

            release.run();
            assertFalse(okButton.isDisabled());
        });
    }
}
