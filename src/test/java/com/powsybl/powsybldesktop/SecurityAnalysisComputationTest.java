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
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.search.NetworkSearch;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.DialogLayer;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Await;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import com.powsybl.security.SecurityAnalysisParameters;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void viewResultsOpensTheNetworksPageOnceTheTabAndTheNetworkAreClosed() {
        List<Route> opened = new ArrayList<>();
        SceneModel[] tab = {null};
        interact(() -> {
            mainModel.addNetwork(network);
            tab[0] = new SceneModel(mainModel, (_, route, _) -> opened.add(route));
        });
        Await.untilOnFx(() -> !mainModel.isBusy(network));
        interact(() -> new Computations(tab[0], networkJobs).runSecurityAnalysis());
        Await.untilOnFx(() -> mainModel.getStudy(network).getSecurityAnalysisResult() != null && !mainModel.isBusy(network));

        interact(() -> {
            tab[0].dispose();
            mainModel.removeNetwork(network);
            mainModel.getNotificationsModel().getNotifications().getFirst().actions().getFirst().handler().accept(OpenTarget.CURRENT_TAB);
        });

        assertEquals(List.of(mainModel.getRoutes().page(Page.NETWORKS)), opened);
    }

    // an update of another network, or a job reading this one, must not have the FX thread compute its buses
    @Test
    void theBusesOfABusyNetworkAreIndexedOnceItIsFree() {
        interact(() -> {
            mainModel.addNetwork(network);
            networkJobs.ensureSearchIndex(network);
        });
        Await.untilOnFx(() -> !mainModel.isBusy(network) && mainModel.getStudy(network).getSearchIndex(network) != null);
        interact(() -> {
            NetworkSearchIndex index = mainModel.getStudy(network).getSearchIndex(network);
            Bus bus = network.getVoltageLevel("VLGEN").getBusView().getBuses().iterator().next();
            Set<NetworkSearch.Kind> buses = EnumSet.of(NetworkSearch.Kind.BUS);
            Runnable release = mainModel.markBusy(network);
            network.getGenerator("GEN").disconnect();
            network.getTwoWindingsTransformer("NGEN_NHV1").getTerminal1().disconnect();

            mainModel.setUpdate();
            assertFalse(index.search(bus.getId(), buses).matches().isEmpty());

            release.run();
            assertTrue(index.search(bus.getId(), buses).matches().stream().noneMatch(match -> match.getId().equals(bus.getId())));
        });
    }
}
