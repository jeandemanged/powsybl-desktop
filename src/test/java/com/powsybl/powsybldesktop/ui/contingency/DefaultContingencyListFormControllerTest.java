/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.contingency;

import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.ContingencyElement;
import com.powsybl.contingency.ContingencyElementType;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class DefaultContingencyListFormControllerTest extends AbstractHeadlessApplicationTest {

    private final Network network = IeeeCdfNetworkFactory.create14();
    private final AtomicReference<ContingencyList> replaced = new AtomicReference<>();
    // what the picker was asked: its title and the ids it was told not to offer
    private final List<Set<String>> excludedIdsAsked = new ArrayList<>();
    private List<String> picked = List.of();
    private DefaultContingencyListFormController controller;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/contingency/default-contingency-list-form.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();
        controller.picker = (_, excludedIds, onPicked) -> {
            excludedIdsAsked.add(excludedIds);
            onPicked.accept(picked);
        };
        controller.setContingencyList(new DefaultContingencyList("explicit", List.of(Contingency.line("L1-2-1"))), new SceneModel(new MainModel()), network, replaced::set);
        stage.setScene(new Scene(root));
        stage.show();
    }

    private List<Contingency> contingencies() {
        return ((DefaultContingencyList) replaced.get()).getContingencies();
    }

    @Test
    void addsOneContingencyPerNetworkElementPicked() {
        picked = List.of("L1-2-1", "B1-G");
        interact(lookup("#addContingenciesFromNetworkButton").<Button>query()::fire);

        // a picked element whose id is already a contingency's gets a suffixed one
        assertEquals(List.of("L1-2-1", "L1-2-1-2", "B1-G"), contingencies().stream().map(Contingency::getId).toList());
        assertEquals(List.of(ContingencyElementType.LINE), types(contingencies().get(1)));
        assertEquals(List.of(ContingencyElementType.GENERATOR), types(contingencies().get(2)));
        TableView<Contingency> table = lookup("#contingenciesTableView").query();
        assertEquals("B1-G", table.getSelectionModel().getSelectedItem().getId());
    }

    @Test
    void addsNetworkElementsPickedToTheSelectedContingency() {
        Button addElements = lookup("#addElementsFromNetworkButton").query();
        assertTrue(addElements.isDisabled());
        TableView<Contingency> table = lookup("#contingenciesTableView").query();
        interact(() -> table.getSelectionModel().select(0));

        picked = List.of("L1-5-1", "B1-G");
        interact(addElements::fire);

        // the elements already there aren't offered
        assertEquals(Set.of("L1-2-1"), excludedIdsAsked.getLast());
        assertEquals(List.of("L1-2-1", "L1-5-1", "B1-G"), contingencies().getFirst().getElements().stream().map(ContingencyElement::getId).toList());
        assertEquals(List.of(ContingencyElementType.LINE, ContingencyElementType.LINE, ContingencyElementType.GENERATOR), types(contingencies().getFirst()));
    }

    private static List<ContingencyElementType> types(Contingency contingency) {
        return contingency.getElements().stream().map(ContingencyElement::getType).toList();
    }
}
