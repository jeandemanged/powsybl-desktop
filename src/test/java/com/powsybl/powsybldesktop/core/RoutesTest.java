/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.commons.report.ReportNode;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.powsybldesktop.navigation.ContainerTab;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.utils.Labels;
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
    void describesThePageThenWhatItShows() {
        assertEquals("Logs", routes.describe(routes.page(Page.LOGS)));
        assertEquals("Generators - " + Labels.networkLabel(network), routes.describe(routes.page(Page.NETWORK_TABLE_GENERATORS, network)));
        assertEquals("Generators - GEN", routes.describe(routes.table(Page.NETWORK_TABLE_GENERATORS, network.getGenerator("GEN"))));
        assertEquals("Substations - P1", routes.describe(routes.container(network.getSubstation("P1"))));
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
