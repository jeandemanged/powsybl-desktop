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
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.powsybldesktop.logs.LogsModel;
import com.powsybl.powsybldesktop.network.NetworkMerges;
import com.powsybl.powsybldesktop.notification.NotificationsModel;
import com.powsybl.powsybldesktop.parameters.ParametersModel;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What every tab of every window shares; what depends on the tab (its network, history...) is in its
 * {@code SceneModel}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class MainModel {
    // here rather than in MainApplication, so that views use it without depending on the application shell
    public static final String APP_TITLE = "PowSyBl Desktop";

    private final ObservableList<Network> networks = FXCollections.observableArrayList();
    // keyed by root network, like networks
    private final Map<Network, NetworkStudy> studies = new HashMap<>();
    private final ObservableList<ReportNode> modifiableReports = FXCollections.observableArrayList();
    // cached, see NavigationHistory's unmodifiable views
    private final ObservableList<ReportNode> reports = FXCollections.unmodifiableObservableList(modifiableReports);
    private final ObjectProperty<Instant> update = new SimpleObjectProperty<>();
    private final ObjectProperty<Map<Network, Network>> detachedNetworks = new SimpleObjectProperty<>();
    private final ObjectProperty<NetworkStructureChange> structureChange = new SimpleObjectProperty<>();
    private final ObjectProperty<ObjectRenaming> objectRenamed = new SimpleObjectProperty<>();
    // the single voltage level touched by the change that triggered the most recent update() firing, or null
    // if the change isn't confined to one (e.g. a load flow run) - read by NetworkIndexing.refreshBuses()
    // to scope its search index refresh instead of re-indexing every bus in the network
    private VoltageLevel updatedVoltageLevel;
    private final ReadOnlyBooleanWrapper studyInProgress = new ReadOnlyBooleanWrapper();
    private final Routes routes = new Routes();
    private final ParametersModel parametersModel = new ParametersModel();
    private final NotificationsModel notificationsModel = new NotificationsModel();
    private final LogsModel logsModel = new LogsModel();
    private final RecentStudies recentStudies;

    public MainModel() {
        this(new RecentStudies());
    }

    public MainModel(RecentStudies recentStudies) {
        this.recentStudies = Objects.requireNonNull(recentStudies);
        update.setValue(Instant.now());
    }

    public void addNetwork(Network network) {
        studies.put(network, new NetworkStudy(network));
        routes.register(network);
        this.networks.add(network);
    }

    public ObservableList<Network> getNetworks() {
        return networks;
    }

    /**
     * The study of {@code network}'s root network, which must be loaded.
     */
    public NetworkStudy getStudy(Network network) {
        NetworkStudy study = studies.get(network.getNetwork());
        if (study == null) {
            throw new IllegalArgumentException("Network " + network.getId() + " is not loaded");
        }
        return study;
    }

    public void removeNetwork(Network network) {
        Objects.requireNonNull(network);
        // first: the listeners of the list look for the routes this kills
        routes.unregister(network);
        networks.remove(network);
        NetworkStudy study = studies.remove(network);
        if (study != null) {
            study.dispose();
        }
    }

    /**
     * Replaces {@code networks} by their merge, unless it would be refused: the networks are then left unchanged.
     */
    public Optional<NetworkMerges.Refusal> mergeNetworks(List<Network> networks) {
        Optional<NetworkMerges.Refusal> refusal = NetworkMerges.refusal(networks);
        if (refusal.isEmpty()) {
            Network merged = Network.merge(networks.toArray(new Network[0]));
            networks.forEach(this::removeNetwork);
            addNetwork(merged);
        }
        return refusal;
    }

    /**
     * Makes {@code subnetworks}, of the same root network, networks of their own. Detaching moves the equipment into a
     * new network and leaves the subnetwork object empty and orphaned, so nothing may keep referencing it: see
     * {@link #detachedNetworksProperty}. The root's search indexes, still holding the moved equipment, are dropped.
     *
     * @return the new networks, in order
     */
    public List<Network> detachSubnetworks(List<Network> subnetworks) {
        getStudy(subnetworks.getFirst()).forgetSubnetworks();
        Map<Network, Network> detachedNetworks = new LinkedHashMap<>();
        for (Network subnetwork : subnetworks) {
            Network detached = subnetwork.detach();
            studies.put(detached, new NetworkStudy(detached));
            routes.register(detached);
            detachedNetworks.put(subnetwork, detached);
        }
        // before the list of networks, whose listeners must no longer find the orphaned subnetworks in a tab
        this.detachedNetworks.set(Collections.unmodifiableMap(detachedNetworks));
        networks.addAll(detachedNetworks.values());
        return List.copyOf(detachedNetworks.values());
    }

    /**
     * The last detached subnetworks, each with the network replacing it.
     */
    public ReadOnlyObjectProperty<Map<Network, Network>> detachedNetworksProperty() {
        return detachedNetworks;
    }

    public void removeAllNetworks() {
        List.copyOf(networks).forEach(this::removeNetwork);
    }

    /**
     * Marks {@code network}'s root network as read or written by a background job, until the returned action
     * (idempotent) is run - a no-op for a network that isn't loaded. FX thread only.
     */
    public Runnable markBusy(Network network) {
        NetworkStudy study = studies.get(network.getNetwork());
        return study == null ? () -> { } : study.markBusy();
    }

    public boolean isBusy(Network network) {
        NetworkStudy study = network == null ? null : studies.get(network.getNetwork());
        return study != null && study.isBusy();
    }

    /**
     * Whether a study is being saved or loaded: the whole application then waits for it, not only the tab it was asked
     * from. Whatever was done meanwhile would be lost once the study is loaded, and the file by exiting.
     */
    public ReadOnlyBooleanProperty studyInProgressProperty() {
        return studyInProgress.getReadOnlyProperty();
    }

    public void setStudyInProgress(boolean inProgress) {
        studyInProgress.set(inProgress);
    }

    public ObjectProperty<Instant> updateProperty() {
        return update;
    }

    public void setUpdate() {
        updatedVoltageLevel = null;
        update.setValue(Instant.now());
    }

    // for a change confined to one voltage level (switch open/close, terminal connect/disconnect) - lets
    // NetworkIndexing.refreshBuses() re-index only that voltage level's buses
    public void setUpdate(VoltageLevel voltageLevel) {
        updatedVoltageLevel = Objects.requireNonNull(voltageLevel);
        update.setValue(Instant.now());
    }

    /**
     * Fired, before the {@link #updateProperty() update} it is followed by, after network objects were created or
     * removed (see {@code NetworkEdits}): views showing the network's structure (container tree, search indexes,
     * statistics) refresh from it; the tabs' navigation histories no longer hold the removed objects.
     */
    /**
     * The last equipment or subnetwork given another id.
     */
    public ReadOnlyObjectProperty<ObjectRenaming> objectRenamedProperty() {
        return objectRenamed;
    }

    public void setObjectRenamed(ObjectRenaming renaming) {
        objectRenamed.set(renaming);
        // not to be equal to the next one, e.g. an id changed back and forth again
        objectRenamed.set(null);
    }

    public ReadOnlyObjectProperty<NetworkStructureChange> structureChangeProperty() {
        return structureChange;
    }

    public void setStructureChange(NetworkStructureChange change) {
        // through null: two changes are equal records when they hold the same objects, e.g. none
        structureChange.setValue(null);
        structureChange.setValue(change);
        setUpdate();
    }

    public VoltageLevel getUpdatedVoltageLevel() {
        return updatedVoltageLevel;
    }

    public Routes getRoutes() {
        return routes;
    }

    public ParametersModel getParametersModel() {
        return parametersModel;
    }

    public NotificationsModel getNotificationsModel() {
        return notificationsModel;
    }

    public LogsModel getLogsModel() {
        return logsModel;
    }

    public RecentStudies getRecentStudies() {
        return recentStudies;
    }

    public void addReport(ReportNode reportNode) {
        Objects.requireNonNull(reportNode);
        routes.register(reportNode);
        modifiableReports.add(reportNode);
    }

    public ObservableList<ReportNode> getReports() {
        return reports;
    }

    public void clearReports() {
        modifiableReports.clear();
        routes.unregisterReports();
    }
}
