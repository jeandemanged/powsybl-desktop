/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.powsybldesktop.core.AbstractNetworkTask;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkStudy;
import com.powsybl.powsybldesktop.core.UnexpectedErrors;
import com.powsybl.powsybldesktop.limitscaling.LimitScalings;
import com.powsybl.powsybldesktop.navigation.*;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.notification.NotificationAction;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import com.powsybl.powsybldesktop.violations.NetworkViolations;
import com.powsybl.security.limitscaling.LimitScaling;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The background jobs keeping what is derived from the loaded networks up to date: their violations, and the search
 * indexes of those shown in a tab.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class NetworkJobs extends AbstractDisposableController {
    private static final Logger LOGGER = LoggerFactory.getLogger(NetworkJobs.class);

    private final MainModel mainModel;
    private final Consumer<OpenTarget> viewLogs;
    // networks whose violations are to be computed once they are no longer busy
    private final Set<Network> pendingViolations = new HashSet<>();
    // networks whose buses are to be indexed again once they are no longer busy
    private final Set<Network> pendingBuses = new HashSet<>();

    /**
     * @param viewLogs opens the logs page, from a failure's notification
     */
    NetworkJobs(MainModel mainModel, Consumer<OpenTarget> viewLogs) {
        this.mainModel = Objects.requireNonNull(mainModel);
        this.viewLogs = Objects.requireNonNull(viewLogs);
        listenerManager.listen(mainModel.getNetworks(), (ListChangeListener<Network>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(this::onAdded);
            }
        });
        mainModel.getNetworks().forEach(this::onAdded);
        listenerManager.listen(mainModel.structureChangeProperty(), (_, _, change) -> {
            if (change != null) {
                mainModel.getStudy(change.rootNetwork()).getSearchIndexes()
                        .forEach((network, index) -> index.applyStructureChange(network, change.created(), change.removed()));
            }
        });
        listenerManager.listen(mainModel.updateProperty(), (_, _, _) -> refreshSearchIndexBuses());
    }

    private void onAdded(Network network) {
        computeViolations(network);
        listenerManager.listen(mainModel.getStudy(network).limitScalingsRevisionProperty(), (_, _, _) -> computeViolations(network));
    }

    // Builds the search index for a newly-selected network once, in the background - a network already cached
    // (or already building) is left alone. Asked for by each tab showing it.
    void ensureSearchIndex(Network network) {
        if (network == null) {
            return;
        }
        NetworkStudy study = mainModel.getStudy(network);
        if (study.getSearchIndex(network) != null || study.isSearchIndexBuilding(network)) {
            return;
        }
        Instant startTimestamp = Instant.now();
        Service<NetworkSearchIndex> searchIndexService = new Service<>() {
            @Override
            protected Task<NetworkSearchIndex> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected NetworkSearchIndex compute() {
                        return NetworkSearchIndex.build(network);
                    }
                };
            }
        };
        searchIndexService.setOnSucceeded(event -> {
            NetworkSearchIndex index = (NetworkSearchIndex) event.getSource().getValue();
            // the network can be a subnetwork, while getNetworks() only holds root networks
            if (mainModel.getNetworks().contains(network.getNetwork())) {
                study.setSearchIndex(network, index);
            } else {
                // the network was removed while its index was still building - don't resurrect a cache entry for it
                index.close();
            }
        });
        searchIndexService.setOnFailed(event -> {
            Throwable exception = event.getSource().getException();
            LOGGER.error(exception.toString(), exception);
            study.searchIndexStateProperty(network).set(NetworkSearchIndex.State.FAILED);
            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", viewLogs);
            mainModel.getNotificationsModel().add(Notification.createError(startTimestamp, "main.search.indexFailed", viewLogsAction));
        });
        study.trackSearchIndexBuild(network, searchIndexService);
        searchIndexService.start();
    }

    // Every loaded network (imported, merged, detached...) gets its violations computed once, in the background; load
    // flow runs and limit scaling changes recompute them afterwards (see Computations). A detached subnetwork's former
    // root keeps its cache: the views skip the violations of equipment no longer in the network.
    // While the network is busy (e.g. a load flow writing it, or the previous computation of its violations), the
    // computation waits for it to be free, several requests meanwhile making a single computation.
    void computeViolations(Network network) {
        if (!mainModel.getNetworks().contains(network)) {
            return;
        }
        NetworkStudy study = mainModel.getStudy(network);
        if (study.isBusy()) {
            onceFree(network, pendingViolations, () -> computeViolations(network));
            return;
        }
        List<LimitScaling> limitScalings = study.getEnabledLimitScalings();
        Service<NetworkViolations> violationsService = new Service<>() {
            @Override
            protected Task<NetworkViolations> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected NetworkViolations compute() {
                        return NetworkViolations.compute(network, LimitScalings.limitsComputer(limitScalings));
                    }
                };
            }
        };
        violationsService.setOnSucceeded(event -> {
            if (mainModel.getNetworks().contains(network)) {
                mainModel.getStudy(network).setViolations((NetworkViolations) event.getSource().getValue());
                mainModel.setUpdate();
            }
        });
        violationsService.setOnFailed(event -> UnexpectedErrors.report(event.getSource().getException()));
        mainModel.getStudy(network).trackComputation(violationsService);
        violationsService.start();
    }

    // several requests while the network is busy make a single run
    private void onceFree(Network network, Set<Network> pending, Runnable action) {
        if (!pending.add(network)) {
            return;
        }
        mainModel.getStudy(network).busyProperty().addListener(new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean busy) {
                if (!busy) {
                    observable.removeListener(this);
                    pending.remove(network);
                    action.run();
                }
            }
        });
    }

    // Bus-view merged buses are recalculated on every topology change (switch open/close, terminal
    // connect/disconnect) - both of which route through mainModel.setUpdate() - so the cached indexes' BUS entries
    // need refreshing too, unlike every other equipment kind (see NetworkSearchIndex's class javadoc). Cheap
    // enough (proportional to bus count, not the whole network) to run synchronously, unlike the initial build. Scoped
    // to just the voltage level the change was confined to when known, cheaper still than the whole-network fallback
    // used when it isn't (e.g. after a load flow run). The networks used by a background job meanwhile, maybe not the one
    // changed, wait for it to end: computing their buses here would race with it.
    private void refreshSearchIndexBuses() {
        VoltageLevel voltageLevel = mainModel.getUpdatedVoltageLevel();
        for (Network rootNetwork : mainModel.getNetworks()) {
            if (voltageLevel != null && voltageLevel.getNetwork() != rootNetwork) {
                continue;
            }
            if (mainModel.isBusy(rootNetwork)) {
                onceFree(rootNetwork, pendingBuses, () -> refreshSearchIndexBuses(rootNetwork));
                continue;
            }
            if (voltageLevel == null) {
                refreshSearchIndexBuses(rootNetwork);
                continue;
            }
            mainModel.getStudy(rootNetwork).getSearchIndexes().forEach((network, index) -> {
                if (network == rootNetwork || network == voltageLevel.getParentNetwork()) {
                    index.refreshBuses(voltageLevel);
                }
            });
        }
    }

    private void refreshSearchIndexBuses(Network rootNetwork) {
        if (mainModel.getNetworks().contains(rootNetwork)) {
            mainModel.getStudy(rootNetwork).getSearchIndexes().forEach((network, index) -> index.refreshBuses(network));
        }
    }
}
