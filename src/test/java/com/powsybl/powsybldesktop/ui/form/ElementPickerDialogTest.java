/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.form;

import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.iidm.network.test.FourSubstationsNodeBreakerFactory;
import com.powsybl.powsybldesktop.contingency.ContingencyElements;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.network.ElementCandidate;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Await;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class ElementPickerDialogTest extends AbstractHeadlessApplicationTest {

    private final Network network = EurostagTutorialExample1Factory.create();

    @Override
    public void start(Stage stage) {
        // built, not shown
    }

    @Test
    void offersTheCandidatesNotAlreadyPickedAndFiltersThem() {
        List<ElementCandidate> candidates = ElementCandidate.of(network.getLineStream());
        ElementPickerDialog[] dialog = new ElementPickerDialog[1];
        interact(() -> dialog[0] = new ElementPickerDialog(new SceneModel(new MainModel()), "t", candidates, Set.of("NHV1_NHV2_1")));
        assertEquals(candidates.size() - 1, dialog[0].listView.getItems().size());
        interact(() -> {
            dialog[0].searchField.setText("nhv1_nhv2");
            dialog[0].selectShownButton.fire();
        });
        assertEquals(List.of("NHV1_NHV2_2"), dialog[0].listView.getItems().stream().map(entry -> entry.candidate().id()).toList());
        assertEquals(List.of("NHV1_NHV2_2"), dialog[0].getResultConverter().apply(ButtonType.OK));
        assertNull(dialog[0].getResultConverter().apply(ButtonType.CANCEL));
    }

    @Test
    void loadsTheNetworksCandidatesInTheBackgroundWithSwitchesHiddenUntilAskedFor() throws TimeoutException {
        Network nodeBreaker = FourSubstationsNodeBreakerFactory.create();
        MainModel mainModel = new MainModel();
        mainModel.addNetwork(nodeBreaker);
        String switchKind = ElementCandidate.switchKind();
        ElementPickerDialog[] dialog = new ElementPickerDialog[1];
        interact(() -> dialog[0] = new ElementPickerDialog(new SceneModel(new MainModel()), "t",
                ElementPickerDialog.fromNetwork(mainModel, nodeBreaker, network -> ElementCandidate.of(ContingencyElements.candidates(network))),
                Set.of(), Set.of(switchKind)));
        // read under the network's busy lock, the dialog disabled meanwhile
        Await.untilOnFx(() -> !dialog[0].searchField.isDisabled());
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(mainModel.isBusy(nodeBreaker));

        assertTrue(nodeBreaker.getSwitchCount() > 0);
        assertFalse(dialog[0].listView.getItems().isEmpty());
        assertTrue(dialog[0].listView.getItems().stream().noneMatch(entry -> entry.candidate().kind().equals(switchKind)));
        interact(dialog[0].selectShownButton::fire);
        assertTrue(dialog[0].getResultConverter().apply(ButtonType.OK).stream().noneMatch(id -> nodeBreaker.getSwitch(id) != null));

        interact(() -> dialog[0].kindCheckBoxes.forEach((kind, checkBox) -> checkBox.setSelected(kind.equals(switchKind))));
        assertEquals(nodeBreaker.getSwitchCount(), dialog[0].listView.getItems().size());

        // checked, then hidden again: not added unseen
        interact(() -> {
            dialog[0].selectShownButton.fire();
            dialog[0].kindCheckBoxes.get(switchKind).setSelected(false);
        });
        assertNull(dialog[0].getResultConverter().apply(ButtonType.OK));
    }

    @Test
    void searchesALargeListOnceTheTypingPauses() throws TimeoutException {
        int count = ElementPickerDialog.INSTANT_FILTER_MAX + 1;
        List<ElementCandidate> candidates = IntStream.range(0, count).mapToObj(i -> new ElementCandidate("ID_" + i, "Name " + i, "Line")).toList();
        ElementPickerDialog[] dialog = new ElementPickerDialog[1];
        interact(() -> dialog[0] = new ElementPickerDialog(new SceneModel(new MainModel()), "t", candidates, Set.of()));
        // checked in the same FX event: once interact returns, a slow machine may already be past the delay
        interact(() -> {
            dialog[0].searchField.setText("name 1234");
            assertEquals(count, dialog[0].listView.getItems().size());
        });
        // "Name 1234" and "Name 12340" to "Name 12349"
        Await.untilOnFx(() -> dialog[0].listView.getItems().size() == 11);
    }

    @Test
    void labelsByNameIdAndKind() {
        assertEquals("NHV1_NHV2_1 — Line", ElementPickerDialog.label(new ElementCandidate("NHV1_NHV2_1", "NHV1_NHV2_1", "Line")));
        assertEquals("North (N1) — Line", ElementPickerDialog.label(new ElementCandidate("N1", "North", "Line")));
    }
}
