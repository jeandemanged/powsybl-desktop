/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.BusbarSection;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.ObjectRenaming;
import com.powsybl.powsybldesktop.core.Routes;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.ui.testutil.SubnetworksTestFactory;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class SceneModelTest {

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

    private final Network network = IeeeCdfNetworkFactory.create14();
    private final Network otherNetwork = IeeeCdfNetworkFactory.create9();
    private final Network root = SubnetworksTestFactory.create();
    private final Network nodeBreaker = root.getSubnetwork(SubnetworksTestFactory.NODE_BREAKER);
    private final Network busBreaker = root.getSubnetwork(SubnetworksTestFactory.BUS_BREAKER);
    private final BusbarSection busbarSection = nodeBreaker.getBusbarSectionStream().findFirst().orElseThrow();

    private final MainModel mainModel = new MainModel();
    private final Routes routes = mainModel.getRoutes();

    // selects networks as a tab does
    private SceneModel tab() {
        SceneModel tab = new SceneModel(mainModel);
        tab.getHistory().currentRouteProperty().addListener((_, _, route) -> {
            if (route != null) {
                tab.selectNetworkOf(route);
            }
        });
        return tab;
    }

    @Test
    void takesTheFirstNetworkLoadedOnly() {
        SceneModel tab = tab();

        mainModel.addNetwork(network);
        mainModel.addNetwork(otherNetwork);

        assertSame(network, tab.getNetwork());
    }

    @Test
    void tabsHaveTheirOwnNetworkHistoryAndDiagramSettings() {
        mainModel.addNetwork(network);
        mainModel.addNetwork(otherNetwork);
        SceneModel tab = tab();
        SceneModel otherTab = tab();

        otherTab.navigate(routes.page(Page.MAP, otherNetwork));
        otherTab.diagramZoomProperty().set(1.5);

        assertSame(otherNetwork, otherTab.getNetwork());
        assertSame(network, tab.getNetwork());
        assertNull(tab.getHistory().getCurrent());
        assertEquals(1, tab.diagramZoomProperty().get());
    }

    @Test
    void closingTheNetworkClearsItAndItsHistory() {
        mainModel.addNetwork(network);
        mainModel.addNetwork(otherNetwork);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.MAP, otherNetwork));
        tab.navigate(routes.page(Page.MAP, network));

        mainModel.removeNetwork(network);

        assertEquals(List.of(routes.page(Page.MAP, otherNetwork)), tab.getHistory().getPast());
        assertSame(otherNetwork, tab.getNetwork());
    }

    @Test
    void aTabLeftWithoutHistoryGoesToTheNetworksPage() {
        mainModel.addNetwork(root);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.MAP, nodeBreaker));

        mainModel.removeNetwork(root);

        assertNull(tab.getNetwork());
        assertEquals(List.of(routes.page(Page.NETWORKS)), tab.getHistory().getPast());
    }

    @Test
    void detachingASubnetworkMovesTheTabToTheNewNetwork() {
        mainModel.addNetwork(root);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.NETWORKS, nodeBreaker));

        Network detached = mainModel.detachSubnetworks(List.of(nodeBreaker)).getFirst();

        assertNotSame(nodeBreaker, detached);
        assertSame(detached, tab.getNetwork());
        assertEquals(List.of(routes.page(Page.NETWORKS, detached)), tab.getHistory().getPast());
    }

    @Test
    void historyFollowsARenamedObject() {
        mainModel.addNetwork(network);
        SceneModel tab = tab();
        tab.navigate(routes.object(Page.EQUIPMENT, network.getGenerator("B1-G")));

        network.getGenerator("B1-G").setId("RENAMED");
        mainModel.setObjectRenamed(new ObjectRenaming(network, "B1-G", "RENAMED"));

        assertSame(network.getGenerator("RENAMED"), routes.objectOf(tab.getHistory().getCurrent()));
    }

    @Test
    void navigationWithinTheSelectedSubnetworkKeepsIt() {
        mainModel.addNetwork(root);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.NETWORKS, nodeBreaker));

        tab.navigate(routes.table(Page.NETWORK_TABLE_BUSBAR_SECTIONS, busbarSection));
        assertSame(nodeBreaker, tab.getNetwork());
        tab.navigate(routes.container(busbarSection.getTerminal().getVoltageLevel()));
        assertSame(nodeBreaker, tab.getNetwork());
    }

    // a tie line between subnetworks is held by the root network, only shown with it selected
    @Test
    void rootNetworkSelectedToShowItsOwnEquipmentIsLeftForTheNextSubnetworkEquipment() {
        mainModel.addNetwork(root);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.NETWORKS, nodeBreaker));

        tab.navigate(routes.table(Page.NETWORK_TABLE_TIE_LINES, root.getTieLine(SubnetworksTestFactory.TIE_LINE)));
        assertSame(root, tab.getNetwork());

        tab.navigate(routes.table(Page.NETWORK_TABLE_BUSBAR_SECTIONS, busbarSection));
        assertSame(nodeBreaker, tab.getNetwork());
    }

    @Test
    void rootNetworkSelectedByTheUserIsKept() {
        mainModel.addNetwork(root);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.NETWORKS, root));

        Route route = routes.table(Page.NETWORK_TABLE_BUSBAR_SECTIONS, busbarSection);
        tab.navigate(route);
        assertSame(root, tab.getNetwork());
        assertSame(busbarSection, routes.selectedOf(tab.getHistory().getCurrent()));
    }

    @Test
    void anotherSubnetworksEquipmentSelectsIt() {
        mainModel.addNetwork(root);
        SceneModel tab = tab();
        tab.navigate(routes.page(Page.NETWORKS, nodeBreaker));

        tab.navigate(routes.container(busBreaker.getVoltageLevel("VLHV1")));
        assertSame(busBreaker, tab.getNetwork());
    }
}
