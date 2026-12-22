/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.commons.report.ReportNode;
import com.powsybl.iidm.network.Bus;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.iidm.network.test.FourSubstationsNodeBreakerFactory;
import com.powsybl.powsybldesktop.navigation.ContainerTab;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class RoutesTest {

    // see MainModelTest
    @BeforeAll
    static void initJavaFxToolkit() {
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        System.setProperty("glass.platform", "Headless");
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException _) {
            // toolkit already started by another test class running in this fork
        }
    }

    private final MainModel mainModel = new MainModel();
    private final Routes routes = mainModel.getRoutes();
    private final Network network = EurostagTutorialExample1Factory.create();

    @BeforeEach
    void setUp() {
        mainModel.addNetwork(network);
    }

    @Test
    void resolvesWhatItBuilds() {
        Route route = Route.parse(routes.container(network.getVoltageLevel("VLGEN"), ContainerTab.AREA, network.getGenerator("GEN")).toString());
        assertEquals(Page.SUBSTATIONS, routes.pageOf(route));
        assertSame(network, routes.networkOf(route));
        assertSame(network.getVoltageLevel("VLGEN"), routes.objectOf(route));
        assertSame(network.getGenerator("GEN"), routes.selectedOf(route));
        assertEquals(ContainerTab.AREA, routes.tabOf(route));
    }

    // computed in a node/breaker voltage level, and maybe with the id of a bus view's one
    @Test
    void resolvesTheBusesOfEachView() {
        Network nodeBreaker = FourSubstationsNodeBreakerFactory.create();
        mainModel.addNetwork(nodeBreaker);
        Bus breakerBus = nodeBreaker.getBusBreakerView().getBuses().iterator().next();
        Bus bus = nodeBreaker.getBusView().getBuses().iterator().next();
        assertSame(breakerBus, routes.selectedOf(routes.table(Page.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW, breakerBus)));
        assertSame(bus, routes.selectedOf(routes.table(Page.NETWORK_TABLE_BUSES_BUS_VIEW, bus)));
    }

    @Test
    void networksWithTheSameIdHaveTheirOwnRoutes() {
        Network twin = EurostagTutorialExample1Factory.create();
        mainModel.addNetwork(twin);
        assertSame(twin, routes.networkOf(routes.page(Page.MAP, twin)));
        assertSame(network, routes.networkOf(routes.page(Page.MAP, network)));
    }

    @Test
    void resolvesSubnetworks() {
        Network other = Network.create("a:b", "test");
        Network merged = Network.merge("merged", EurostagTutorialExample1Factory.create(), other);
        mainModel.addNetwork(merged);
        Network subnetwork = merged.getSubnetwork("a:b");
        Route route = routes.page(Page.MAP, subnetwork);
        assertSame(subnetwork, routes.networkOf(route));
        assertSame(merged, routes.networkOf(routes.in(route, merged)));
    }

    @Test
    void onlyWhatIsLeftSurvivesARemoval() {
        Route table = routes.table(Page.NETWORK_TABLE_LOADS, network.getLoad("LOAD"));
        Route other = routes.table(Page.NETWORK_TABLE_GENERATORS, network.getGenerator("GEN"));
        network.getLoad("LOAD").remove();
        assertEquals(routes.page(Page.NETWORK_TABLE_LOADS, network), routes.surviving(table));
        assertEquals(other, routes.surviving(other));
        mainModel.removeNetwork(network);
        assertNull(routes.surviving(other));
        assertEquals(Route.of("logs"), routes.surviving(Route.of("logs")));
    }

    @Test
    void followsARenamedObject() {
        Route route = routes.table(Page.NETWORK_TABLE_LOADS, network.getLoad("LOAD"));
        assertEquals("L2", routes.renamed(route, new ObjectRenaming(network, "LOAD", "L2")).param("selected"));
        assertEquals(route, routes.renamed(route, new ObjectRenaming(network, "GEN", "G2")));
    }

    @Test
    void theTitleIsTheObjectThenThePageWithoutTheNetwork() {
        assertEquals("Logs", routes.title(routes.page(Page.LOGS), true));
        assertEquals("Generators", routes.title(routes.page(Page.NETWORK_TABLE_GENERATORS, network), false));
        assertEquals("Generators – sim1", routes.title(routes.page(Page.NETWORK_TABLE_GENERATORS, network), true));
        assertEquals("GEN – Details", routes.title(routes.object(Page.EQUIPMENT, network.getGenerator("GEN")), false));
        assertEquals("P1 – Single Line Diagram", routes.title(routes.container(network.getSubstation("P1")), false));
        assertEquals("P1 – Lines", routes.title(routes.container(network.getSubstation("P1"), ContainerTab.LINES), false));
        assertEquals("Substations", routes.title(routes.page(Page.SUBSTATIONS, network), false));
        // which changes with each click on a row
        assertEquals("Generators", routes.title(routes.table(Page.NETWORK_TABLE_GENERATORS, network.getGenerator("GEN")), false));
    }

    @Test
    void theHistoryTellsTheRowTheContingencyAndAnotherNetwork() {
        Route table = routes.table(Page.NETWORK_TABLE_GENERATORS, network.getGenerator("GEN"));
        assertEquals("Generators (GEN)", routes.historyLabel(table, network));
        assertEquals("Generators (GEN) – sim1", routes.historyLabel(table, null));
        assertEquals("Generators (GEN) – sim1", routes.describe(table));
        assertEquals("NHV1_NHV2_1 – Flow Violations (N-1)",
                routes.historyLabel(routes.securityAnalysisFlowViolations(network.getLine("NHV1_NHV2_1"), "N-1"), network));
        assertEquals("N-1 – Disconnected Elements", routes.historyLabel(routes.disconnectedElements(network, "N-1"), network));
    }

    @Test
    void longNamesAreCutInTheirMiddle() {
        network.getGenerator("GEN").setName("A_VERY_LONG_NAME_OF_A_GENERATOR_1");
        Route route = routes.object(Page.EQUIPMENT, network.getGenerator("GEN"));
        assertEquals("A_VERY_LON…NERATOR_1 – Details", routes.title(route, false));
        assertEquals("A_VERY_LONG_NAME_OF_A_GENERATOR_1 – Details – sim1", routes.describe(route));
    }

    @Test
    void aClearedReportsRouteNeverShowsAnotherReport() {
        ReportNode report = ReportNode.newRootReportNode().withAllResourceBundlesFromClasspath().withMessageTemplate("desktop.loadFlow").build();
        mainModel.addReport(report);
        Route route = routes.report(report);
        assertSame(report, routes.reportOf(route));

        mainModel.clearReports();
        mainModel.addReport(ReportNode.newRootReportNode().withAllResourceBundlesFromClasspath().withMessageTemplate("desktop.loadFlow").build());

        assertNull(routes.reportOf(route));
        assertEquals(routes.page(Page.REPORTS), routes.report(report));
    }

    @Test
    void pickingAnotherNetworkKeepsThePageUnlessItIsAboutAnObject() {
        Network other = EurostagTutorialExample1Factory.create();
        mainModel.addNetwork(other);
        assertEquals(routes.page(Page.MAP, other), routes.switchNetwork(routes.page(Page.MAP, network), other));
        assertEquals(routes.page(Page.SUBSTATIONS, other), routes.switchNetwork(routes.container(network.getSubstation("P1")), other));
        assertEquals(routes.page(Page.NETWORKS, other), routes.switchNetwork(routes.object(Page.EQUIPMENT, network.getLoad("LOAD")), other));
        assertEquals(routes.page(Page.LOGS), routes.switchNetwork(routes.page(Page.LOGS), other));
    }
}
