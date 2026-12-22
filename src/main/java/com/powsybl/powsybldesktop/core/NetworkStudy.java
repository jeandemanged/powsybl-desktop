/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.iidm.network.Network;
import com.powsybl.loadflow.LoadFlowResult;
import com.powsybl.openrao.data.crac.api.Crac;
import com.powsybl.openrao.data.raoresult.api.RaoResult;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.sensitivity.SensitivityFactorMatrix;
import com.powsybl.powsybldesktop.violations.NetworkViolations;
import com.powsybl.security.SecurityAnalysisResult;
import com.powsybl.security.limitscaling.LimitScaling;
import com.powsybl.sensitivity.SensitivityAnalysisResult;
import com.powsybl.sensitivity.SensitivityVariableSet;
import javafx.beans.Observable;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Service;
import javafx.concurrent.Worker;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Everything the app holds about one loaded root network and its subnetworks: computation results, contingency
 * lists, limit scalings, sensitivity factors and variable sets, the CRAC, running background jobs, search indexes and Map views. Created and disposed of by {@link MainModel}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class NetworkStudy {
    private final Network network;
    // results are kept per root network only: load flow and security analysis always run on the root, never a
    // subnetwork (see MainController.onLoadFlow), and so are violations
    private LoadFlowResult loadFlowResult;
    private SecurityAnalysisResult securityAnalysisResult;
    private SensitivityAnalysisResult sensitivityAnalysisResult;
    // the matrices and AC/DC the sensitivity analysis result was computed with, which it doesn't hold
    private List<SensitivityFactorMatrix> sensitivityAnalysisMatrices = List.of();
    private boolean sensitivityAnalysisDc;
    private final ObservableList<SensitivityFactorMatrix> sensitivityFactorMatrices = FXCollections.observableArrayList();
    private final ObservableList<SensitivityVariableSet> sensitivityVariableSets = FXCollections.observableArrayList();
    // the CRAC of the remedial action optimization, null when the study has none
    private final ObjectProperty<Crac> crac = new SimpleObjectProperty<>();
    // the report of the CRAC's creation by its import: what was ignored or altered, and why
    private List<String> cracCreationReport = List.of();
    // bumped on any change of the CRAC: replaced, or edited in place (CracEdits)
    private final ReadOnlyIntegerWrapper cracRevision = new ReadOnlyIntegerWrapper();
    private RaoResult raoResult;
    // the CRAC the RAO result refers to (the run's copy, see RaoRun), the study's it was copied from, and whether it was
    // AC or DC, which it doesn't hold
    private Crac raoCrac;
    private Crac raoSourceCrac;
    private int raoSourceCracRevision;
    private boolean raoDc;
    private NetworkViolations violations = NetworkViolations.EMPTY;
    private final ObservableList<ContingencyList> contingencyLists = FXCollections.observableArrayList();
    // Whether a sublist is included when contingencies are resolved for a security analysis run, keyed by
    // identity since editing a sublist's form replaces it with a brand-new instance (see ContingenciesController's
    // showForm/onReplace) rather than mutating it in place - transferContingencyListEnabled carries the flag
    // over to the replacement so an edit doesn't silently re-enable a sublist the user disabled.
    private final Map<ContingencyList, BooleanProperty> contingencyListEnabled = new IdentityHashMap<>();
    // Ordered: of several scalings matching the same limit, the last one wins. Enabled flags keyed by identity like
    // the contingency lists', a LimitScaling being immutable too
    private final ObservableList<LimitScaling> limitScalings = FXCollections.observableArrayList();
    private final Map<LimitScaling, BooleanProperty> limitScalingEnabled = new IdentityHashMap<>();
    // bumped on any change of the enabled scalings, their order included: violations are recomputed on it
    private final ReadOnlyIntegerWrapper limitScalingsRevision = new ReadOnlyIntegerWrapper();
    // the enabled scalings the security analysis result was computed with, to tell whether it is outdated
    private List<LimitScaling> securityAnalysisLimitScalings = List.of();
    // Running background operations, kept here rather than in the shell so that every window knows them and none
    // allows a second concurrent run on the same network
    private final Set<Service<?>> computationServices = new HashSet<>();
    // keyed by the root network or one of its subnetworks, like the Map views
    private final Map<Network, NetworkSearchIndex> searchIndexes = new HashMap<>();
    private final Map<Network, Service<?>> searchIndexServices = new HashMap<>();
    private final Map<Network, ObjectProperty<NetworkSearchIndex.State>> searchIndexStates = new HashMap<>();
    private final Map<Network, MapView> mapViews = new HashMap<>();
    // Background jobs (computations, search index/map builds, diagram renders) currently reading or writing the
    // network: IIDM isn't thread-safe, so the UI doesn't edit it while any of them runs
    private int busyCount;
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();

    /**
     * Center and zoom of the Map view, as last panned or zoomed by the user.
     */
    public record MapView(double latitude, double longitude, double zoom) {
    }

    NetworkStudy(Network network) {
        this.network = Objects.requireNonNull(network);
        limitScalings.addListener((Observable _) -> bumpLimitScalingsRevision());
    }

    public Network getNetwork() {
        return network;
    }

    public LoadFlowResult getLoadFlowResult() {
        return loadFlowResult;
    }

    public void setLoadFlowResult(LoadFlowResult loadFlowResult) {
        this.loadFlowResult = Objects.requireNonNull(loadFlowResult);
    }

    public SecurityAnalysisResult getSecurityAnalysisResult() {
        return securityAnalysisResult;
    }

    public void setSecurityAnalysisResult(SecurityAnalysisResult securityAnalysisResult) {
        this.securityAnalysisResult = Objects.requireNonNull(securityAnalysisResult);
    }

    public SensitivityAnalysisResult getSensitivityAnalysisResult() {
        return sensitivityAnalysisResult;
    }

    public List<SensitivityFactorMatrix> getSensitivityAnalysisMatrices() {
        return sensitivityAnalysisMatrices;
    }

    public boolean isSensitivityAnalysisDc() {
        return sensitivityAnalysisDc;
    }

    public void setSensitivityAnalysisResult(SensitivityAnalysisResult result, List<SensitivityFactorMatrix> matrices, boolean dc) {
        this.sensitivityAnalysisResult = Objects.requireNonNull(result);
        this.sensitivityAnalysisMatrices = List.copyOf(matrices);
        this.sensitivityAnalysisDc = dc;
    }

    public ObservableList<SensitivityFactorMatrix> getSensitivityFactorMatrices() {
        return sensitivityFactorMatrices;
    }

    public ObservableList<SensitivityVariableSet> getSensitivityVariableSets() {
        return sensitivityVariableSets;
    }

    public ObjectProperty<Crac> cracProperty() {
        return crac;
    }

    public Crac getCrac() {
        return crac.get();
    }

    public List<String> getCracCreationReport() {
        return cracCreationReport;
    }

    /**
     * Replaces the CRAC, null for none, with the report of its creation.
     */
    public void setCrac(Crac newCrac, List<String> creationReport) {
        cracCreationReport = List.copyOf(creationReport);
        crac.set(newCrac);
        cracEdited();
    }

    public ReadOnlyIntegerProperty cracRevisionProperty() {
        return cracRevision.getReadOnlyProperty();
    }

    /**
     * To be called after an edit of the CRAC in place.
     */
    public void cracEdited() {
        cracRevision.set(cracRevision.get() + 1);
    }

    public RaoResult getRaoResult() {
        return raoResult;
    }

    public Crac getRaoCrac() {
        return raoCrac;
    }

    /**
     * The study's CRAC the RAO result was computed with: the result is outdated when it is no longer the study's.
     */
    public Crac getRaoSourceCrac() {
        return raoSourceCrac;
    }

    /**
     * Whether the CRAC was replaced or edited since the RAO result was computed.
     */
    public boolean isRaoResultOutdated() {
        return raoResult != null && (getCrac() != raoSourceCrac || cracRevision.get() != raoSourceCracRevision);
    }

    public boolean isRaoDc() {
        return raoDc;
    }

    public void setRaoResult(RaoResult result, Crac resultCrac, Crac sourceCrac, int sourceCracRevision, boolean dc) {
        this.raoSourceCracRevision = sourceCracRevision;
        this.raoResult = Objects.requireNonNull(result);
        this.raoCrac = Objects.requireNonNull(resultCrac);
        this.raoSourceCrac = Objects.requireNonNull(sourceCrac);
        this.raoDc = dc;
    }

    public NetworkViolations getViolations() {
        return violations;
    }

    public void setViolations(NetworkViolations violations) {
        this.violations = Objects.requireNonNull(violations);
    }

    public ObservableList<ContingencyList> getContingencyLists() {
        return contingencyLists;
    }

    public BooleanProperty contingencyListEnabledProperty(ContingencyList list) {
        return contingencyListEnabled.computeIfAbsent(list, _ -> new SimpleBooleanProperty(true));
    }

    public void transferContingencyListEnabled(ContingencyList from, ContingencyList to) {
        BooleanProperty property = contingencyListEnabled.remove(from);
        if (property != null) {
            contingencyListEnabled.put(to, property);
        }
    }

    public ObservableList<LimitScaling> getLimitScalings() {
        return limitScalings;
    }

    public BooleanProperty limitScalingEnabledProperty(LimitScaling scaling) {
        return limitScalingEnabled.computeIfAbsent(scaling, _ -> {
            BooleanProperty property = new SimpleBooleanProperty(true);
            property.addListener((Observable _) -> bumpLimitScalingsRevision());
            return property;
        });
    }

    public void transferLimitScalingEnabled(LimitScaling from, LimitScaling to) {
        BooleanProperty property = limitScalingEnabled.remove(from);
        if (property != null) {
            limitScalingEnabled.put(to, property);
        }
    }

    /**
     * The enabled limit scalings, in order.
     */
    public List<LimitScaling> getEnabledLimitScalings() {
        return limitScalings.stream().filter(scaling -> limitScalingEnabledProperty(scaling).get()).toList();
    }

    public ReadOnlyIntegerProperty limitScalingsRevisionProperty() {
        return limitScalingsRevision.getReadOnlyProperty();
    }

    private void bumpLimitScalingsRevision() {
        limitScalingsRevision.set(limitScalingsRevision.get() + 1);
    }

    public List<LimitScaling> getSecurityAnalysisLimitScalings() {
        return securityAnalysisLimitScalings;
    }

    public void setSecurityAnalysisLimitScalings(List<LimitScaling> securityAnalysisLimitScalings) {
        this.securityAnalysisLimitScalings = List.copyOf(securityAnalysisLimitScalings);
    }

    /**
     * Tracks a load flow, security or sensitivity analysis or RAO run (or another job going on with the network, e.g. a
     * CRAC import) until it ends, for {@link #dispose} to cancel it.
     */
    public void trackComputation(Service<?> service) {
        computationServices.add(service);
        onDone(service, () -> computationServices.remove(service));
    }

    public NetworkSearchIndex getSearchIndex(Network network) {
        return searchIndexes.get(network);
    }

    /**
     * The built search indexes, by network (the root network and its subnetworks).
     */
    public Map<Network, NetworkSearchIndex> getSearchIndexes() {
        return Collections.unmodifiableMap(searchIndexes);
    }

    public void setSearchIndex(Network network, NetworkSearchIndex index) {
        searchIndexes.put(Objects.requireNonNull(network), Objects.requireNonNull(index));
        searchIndexStateProperty(network).set(NetworkSearchIndex.State.READY);
    }

    /**
     * The state of the search index of {@code network}, the root network or one of its subnetworks.
     */
    public ObjectProperty<NetworkSearchIndex.State> searchIndexStateProperty(Network network) {
        return searchIndexStates.computeIfAbsent(Objects.requireNonNull(network),
                _ -> new SimpleObjectProperty<>(NetworkSearchIndex.State.NOT_BUILT));
    }

    public boolean isSearchIndexBuilding(Network network) {
        return searchIndexServices.containsKey(network);
    }

    public void trackSearchIndexBuild(Network network, Service<?> service) {
        searchIndexServices.put(network, service);
        searchIndexStateProperty(network).set(NetworkSearchIndex.State.BUILDING);
        onDone(service, () -> searchIndexServices.remove(network));
    }

    private static void onDone(Service<?> service, Runnable action) {
        service.stateProperty().addListener((_, _, newState) -> {
            if (newState == Worker.State.SUCCEEDED || newState == Worker.State.FAILED || newState == Worker.State.CANCELLED) {
                action.run();
            }
        });
    }

    /**
     * The Map view's last view of {@code network}, or null if the user never panned or zoomed it: the view is then
     * fitted to the network.
     */
    public MapView getMapView(Network network) {
        return mapViews.get(network);
    }

    public void setMapView(Network network, MapView mapView) {
        mapViews.put(Objects.requireNonNull(network), Objects.requireNonNull(mapView));
    }

    /**
     * Marks the network as read or written by a background job, until the returned action (idempotent) is run.
     * FX thread only.
     */
    Runnable markBusy() {
        busyCount++;
        busy.set(true);
        boolean[] released = {false};
        return () -> {
            if (!released[0]) {
                released[0] = true;
                busyCount--;
                busy.set(busyCount > 0);
            }
        };
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    public boolean isBusy() {
        return busy.get();
    }

    /**
     * Drops what refers to subnetworks about to be detached: the search indexes (the root's ones still hold the
     * moved equipment) and Map views. Contingency lists stay with the root network they were edited for.
     */
    void forgetSubnetworks() {
        cancel(List.copyOf(searchIndexServices.values()));
        closeSearchIndexes();
        mapViews.clear();
    }

    // cancelled first, so that a run finishing afterwards can't store a result for the removed network
    void dispose() {
        cancel(List.copyOf(computationServices));
        cancel(List.copyOf(searchIndexServices.values()));
        closeSearchIndexes();
    }

    // copied first by the callers: cancelling runs the services' onCancelled handlers, which untrack them
    private static void cancel(List<Service<?>> services) {
        services.forEach(Service::cancel);
    }

    private void closeSearchIndexes() {
        searchIndexes.values().forEach(NetworkSearchIndex::close);
        searchIndexes.clear();
        searchIndexStates.values().forEach(state -> state.set(NetworkSearchIndex.State.NOT_BUILT));
    }
}
