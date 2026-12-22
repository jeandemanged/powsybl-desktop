/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.commons.report.ReportNode;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.NetworkFactory;
import com.powsybl.loadflow.LoadFlowParameters;
import com.powsybl.loadflow.LoadFlowResult;
import com.powsybl.loadflow.LoadFlowResultImpl;
import com.powsybl.openloadflow.sa.OpenSecurityAnalysisParameters;
import com.powsybl.powsybldesktop.network.NetworkMerges;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.security.SecurityAnalysisParameters;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class MainModelTest {

    // MainModel starts a LogsModel Timeline, which needs the JavaFX toolkit up (headless, no display needed here).
    // Must NOT set testfx.headless: that's a global JVM system property that would make TestFX's
    // ApplicationLauncherImpl (used by every AbstractHeadlessApplicationTest subclass sharing this
    // forked JVM) try to load the openjfx-monocle classes this project no longer depends on.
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

    private final MainModel model = new MainModel();

    @Test
    void removeAllNetworksEmptiesTheList() {
        model.addNetwork(IeeeCdfNetworkFactory.create14());
        model.addNetwork(IeeeCdfNetworkFactory.create14());

        model.removeAllNetworks();

        assertTrue(model.getNetworks().isEmpty());
    }

    @Test
    void notificationLifecycle() {
        Notification running = Notification.createRunning("loading", null);
        model.getNotificationsModel().add(running);
        assertEquals(List.of(running), model.getNotificationsModel().getNotifications());

        Notification success = Notification.createSuccess(running.startTimestamp(), "done");
        model.getNotificationsModel().replace(running, success);
        assertEquals(List.of(success), model.getNotificationsModel().getNotifications());

        model.getNotificationsModel().remove(success);
        assertTrue(model.getNotificationsModel().getNotifications().isEmpty());
    }

    @Test
    void networkStaysBusyUntilEveryJobReleasesIt() {
        Network merged = Network.merge("MERGED",
                NetworkFactory.findDefault().createNetwork("N1", "test"),
                NetworkFactory.findDefault().createNetwork("N2", "test"));
        Network subnetwork1 = merged.getSubnetwork("N1");
        model.addNetwork(merged);

        Runnable release1 = model.markBusy(merged);
        Runnable release2 = model.markBusy(merged.getSubnetwork("N2"));
        assertTrue(model.isBusy(subnetwork1), "busy is tracked per root network");
        assertTrue(model.getStudy(merged).busyProperty().get());

        release1.run();
        release1.run();
        assertTrue(model.getStudy(merged).busyProperty().get(), "a release is idempotent, and the other job still runs");

        release2.run();
        assertFalse(model.getStudy(merged).busyProperty().get());
    }

    @Test
    void clearNotificationsKeepsRunningOnes() {
        Notification running = Notification.createRunning("loading", () -> { });
        Notification done = Notification.createSuccess(Instant.now(), "done");
        model.getNotificationsModel().add(running);
        model.getNotificationsModel().add(done);

        model.getNotificationsModel().clear();

        assertEquals(List.of(running), model.getNotificationsModel().getNotifications(), "a running notification carries the only Cancel button");
    }

    @Test
    void replaceNotificationAddsWhenOldNotificationIsMissing() {
        Notification success = Notification.createSuccess(Instant.now(), "done");

        model.getNotificationsModel().replace(Notification.createRunning("loading", null), success);

        assertEquals(List.of(success), model.getNotificationsModel().getNotifications());
    }

    @Test
    void loadFlowResultIsKeyedByRootNetworkRegardlessOfWhichSubnetworkIsPassed() {
        Network network1 = NetworkFactory.findDefault().createNetwork("N1", "test");
        Network network2 = NetworkFactory.findDefault().createNetwork("N2", "test");
        Network merged = Network.merge("MERGED", network1, network2);
        Network subnetwork1 = merged.getSubnetwork("N1");
        LoadFlowResult result = new LoadFlowResultImpl(true, Map.of(), null);
        model.addNetwork(merged);

        model.getStudy(merged).setLoadFlowResult(result);

        assertSame(result, model.getStudy(merged).getLoadFlowResult());
        assertSame(result, model.getStudy(subnetwork1).getLoadFlowResult());
    }

    @Test
    void mergeNetworksReplacesThemByTheirMerge() {
        Network network1 = NetworkFactory.findDefault().createNetwork("N1", "test");
        Network network2 = NetworkFactory.findDefault().createNetwork("N2", "test");
        model.addNetwork(network1);
        model.addNetwork(network2);

        assertEquals(Optional.empty(), model.mergeNetworks(List.of(network1, network2)));
        Network merged = model.getNetworks().getFirst();
        assertEquals(1, model.getNetworks().size());
        assertEquals(List.of("N1", "N2"), merged.getSubnetworks().stream().map(Network::getId).sorted().toList());
    }

    @Test
    void refusedMergeLeavesNetworksUnchanged() {
        Network network1 = IeeeCdfNetworkFactory.create14();
        Network network2 = IeeeCdfNetworkFactory.create30();
        model.addNetwork(network1);
        model.addNetwork(network2);
        int substationCount = network1.getSubstationCount();

        assertTrue(model.mergeNetworks(List.of(network1, network2)).orElseThrow() instanceof NetworkMerges.SharedIds);
        assertEquals(List.of(network1, network2), model.getNetworks());
        assertEquals(substationCount, network1.getSubstationCount());
    }

    @Test
    void detachSubnetworksReplacesThemByNetworksOfTheirOwn() {
        Network merged = Network.merge("MERGED",
                NetworkFactory.findDefault().createNetwork("N1", "test"),
                NetworkFactory.findDefault().createNetwork("N2", "test"));
        Network subnetwork1 = merged.getSubnetwork("N1");
        model.addNetwork(merged);
        ContingencyList list = new DefaultContingencyList("list", List.of());
        model.getStudy(merged).getContingencyLists().add(list);

        Network detached = model.detachSubnetworks(List.of(subnetwork1)).getFirst();
        assertEquals("N1", detached.getId());
        assertNotSame(subnetwork1, detached);
        assertEquals(List.of(merged, detached), model.getNetworks());
        assertEquals(List.of(list), model.getStudy(merged).getContingencyLists(), "lists stay with the root network they were edited for");
        assertTrue(model.getStudy(detached).getContingencyLists().isEmpty());
    }

    @Test
    void contingencyListsAreKeyedByRootNetwork() {
        Network merged = Network.merge("MERGED",
                NetworkFactory.findDefault().createNetwork("N1", "test"),
                NetworkFactory.findDefault().createNetwork("N2", "test"));
        model.addNetwork(merged);

        assertSame(model.getStudy(merged).getContingencyLists(), model.getStudy(merged.getSubnetwork("N1")).getContingencyLists());
        assertSame(model.getStudy(merged).getContingencyLists(), model.getStudy(merged.getSubnetwork("N2")).getContingencyLists());
    }

    @Test
    void securityAnalysisParametersStartsWiredToTheSameLoadFlowParametersInstance() {
        assertNotNull(model.getParametersModel().securityAnalysisParametersProperty().get().getExtension(OpenSecurityAnalysisParameters.class));
        assertSame(model.getParametersModel().loadFlowParametersProperty().get(), model.getParametersModel().securityAnalysisParametersProperty().get().getLoadFlowParameters());
    }

    @Test
    void replacingLoadFlowParametersRewiresSecurityAnalysisParameters() {
        LoadFlowParameters replacement = new LoadFlowParameters();

        model.getParametersModel().loadFlowParametersProperty().setValue(replacement);

        assertSame(replacement, model.getParametersModel().securityAnalysisParametersProperty().get().getLoadFlowParameters());
    }

    @Test
    void replacingSecurityAnalysisParametersDiscardsItsOwnEmbeddedLoadFlowParameters() {
        SecurityAnalysisParameters imported = new SecurityAnalysisParameters();
        imported.setLoadFlowParameters(new LoadFlowParameters().setDc(true)); // stale, from e.g. an imported JSON file

        model.getParametersModel().securityAnalysisParametersProperty().setValue(imported);

        assertSame(model.getParametersModel().loadFlowParametersProperty().get(), imported.getLoadFlowParameters());
    }

    @Test
    void reportsAccumulateAndClear() {
        ReportNode report = ReportNode.newRootReportNode().withAllResourceBundlesFromClasspath().withMessageTemplate("desktop.loadFlow").build();

        model.addReport(report);
        assertEquals(List.of(report), model.getReports());

        model.clearReports();
        assertTrue(model.getReports().isEmpty());
    }
}
