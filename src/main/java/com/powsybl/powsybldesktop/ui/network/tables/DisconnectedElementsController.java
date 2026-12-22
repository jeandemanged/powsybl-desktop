/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.network.ElementCandidate;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SceneView;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.security.SecurityAnalysisResult;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The page of the elements a contingency disconnected besides its own (the security analysis results' Disconnected
 * Elements column): their type, id and name, by type then id.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class DisconnectedElementsController extends AbstractDisposableController implements SceneView {

    @FXML
    Label titleLabel;
    @FXML
    TableView<ElementCandidate> elementsTableView;
    @FXML
    TableColumn<ElementCandidate, String> kindColumn;
    @FXML
    TableColumn<ElementCandidate, String> idColumn;
    @FXML
    TableColumn<ElementCandidate, String> nameColumn;

    private SceneModel sceneModel;
    private String contingencyId;

    @FXML
    private void initialize() {
        configure(kindColumn, ElementCandidate::kind);
        configure(idColumn, ElementCandidate::id);
        configure(nameColumn, ElementCandidate::name);
    }

    private static void configure(TableColumn<ElementCandidate, String> column, Function<ElementCandidate, String> getter) {
        column.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(getter.apply(cellData.getValue())));
    }

    @Override
    public void setSceneModel(SceneModel sceneModel) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        listenerManager.listen(sceneModel.networkProperty(), (_, _, _) -> refresh());
        // another analysis, a removed element
        listenerManager.listen(sceneModel.getMainModel().updateProperty(), (_, _, _) -> refresh());
    }

    /**
     * Shows the elements disconnected by {@code contingencyId}, none for a contingency not in the results.
     */
    public void show(String contingencyId) {
        this.contingencyId = contingencyId;
        refresh();
    }

    private void refresh() {
        titleLabel.setText(contingencyId == null ? null : Messages.get("securityAnalysisResults.disconnectedElements.title", contingencyId));
        Network network = sceneModel.getNetwork();
        SecurityAnalysisResult result = network == null ? null : sceneModel.getMainModel().getStudy(network).getSecurityAnalysisResult();
        List<ElementCandidate> elements = result == null ? List.of() : result.getPostContingencyResults().stream()
                .filter(postContingency -> postContingency.getContingency().getId().equals(contingencyId))
                .findFirst()
                .map(postContingency -> SecurityAnalysisResultsController.disconnectedElements(postContingency, network.getNetwork()))
                .orElse(List.of());
        elementsTableView.getItems().setAll(elements.stream()
                .sorted(Comparator.comparing(ElementCandidate::kind).thenComparing(ElementCandidate::id))
                .toList());
    }
}
