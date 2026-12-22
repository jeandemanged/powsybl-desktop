/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.iidm.network.Bus;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.openloadflow.sa.OpenSecurityAnalysisParameters;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.DialogLayer;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Await;
import com.powsybl.security.SecurityAnalysisParameters;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class SecurityAnalysisComputationTest extends AbstractHeadlessApplicationTest {

    private final Network network = EurostagTutorialExample1Factory.createWithLFResults();

    private MainModel mainModel;
    private SceneModel sceneModel;
    private NetworkJobs networkJobs;
    private Computations computations;

    @Override
    public void start(Stage stage) {
        mainModel = new MainModel();
        sceneModel = new SceneModel(mainModel);
        networkJobs = new NetworkJobs(mainModel, _ -> { });
        computations = new Computations(sceneModel, networkJobs);
        stage.setScene(new Scene(new DialogLayer(sceneModel)));
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(networkJobs::dispose);
    }

    private static double readVoltages(Network network) {
        return network.getBusView().getBusStream().mapToDouble(Bus::getV).sum();
    }

    @Test
    void networkStaysReadableFromTheFxThreadDuringAndAfterAMultiThreadedSecurityAnalysis() {
        interact(() -> {
            SecurityAnalysisParameters parameters = new SecurityAnalysisParameters();
            // OpenLoadFlow switches the network to thread-local variants for a multi-threaded analysis only
            parameters.addExtension(OpenSecurityAnalysisParameters.class, new OpenSecurityAnalysisParameters().setThreadCount(2));
            mainModel.getParametersModel().securityAnalysisParametersProperty().set(parameters);
            mainModel.addNetwork(network);
            mainModel.getStudy(network).getContingencyLists().add(new DefaultContingencyList("lines",
                    List.of(Contingency.line("NHV1_NHV2_1"), Contingency.line("NHV1_NHV2_2"))));
        });
        // e.g. the search index being built
        Await.untilOnFx(() -> !mainModel.isBusy(network));

        interact(() -> {
            computations.runSecurityAnalysis();

            assertTrue(network.getVariantManager().isVariantMultiThreadAccessAllowed());
            readVoltages(network);
        });

        Await.until(() -> mainModel.getStudy(network).getSecurityAnalysisResult() != null);
        interact(() -> {
            assertFalse(network.getVariantManager().isVariantMultiThreadAccessAllowed());
            readVoltages(network);
        });
    }
}
