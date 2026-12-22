/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkStructureChange;
import com.powsybl.powsybldesktop.core.NetworkStudy;
import com.powsybl.powsybldesktop.core.ObjectRenaming;
import com.powsybl.powsybldesktop.core.Routes;
import com.powsybl.powsybldesktop.navigation.NavigationHistory;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;

import java.util.Map;
import java.util.Objects;

/**
 * What a view controller sees of the application: the shared {@link MainModel}, plus what is its tab's own, as in a web
 * browser: the network shown, the navigation history, and the diagram display settings. Tabs don't depend on each
 * other: each may show another network.
 * <p>
 * A tab without network takes the first one loaded, and has none once its network is closed; what its history held of
 * removed networks and network objects is forgotten.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class SceneModel {

    private final MainModel mainModel;
    private final Navigator navigator;
    private final NavigationHistory history = new NavigationHistory();
    private final ReadOnlyObjectWrapper<Network> network = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyBooleanWrapper networkBusy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyObjectWrapper<NetworkSearchIndex.State> searchIndexState = new ReadOnlyObjectWrapper<>(NetworkSearchIndex.State.NOT_BUILT);
    private final DoubleProperty diagramZoom = new SimpleDoubleProperty(1.0);
    private final BooleanProperty diagramFitToScreen = new SimpleBooleanProperty(false);
    private final IntegerProperty diagramAreaDepth = new SimpleIntegerProperty(1);
    private boolean treeShown;
    private final ObservableList<TabDialog<?>> dialogs = FXCollections.observableArrayList();
    // the network, when it is a root network selected by navigation to show its own equipment rather than by the user,
    // see inNetworkToShow
    private Network implicitlySelectedRoot;

    private final ListChangeListener<Network> networksListener = this::onNetworksChange;
    private final ChangeListener<Map<Network, Network>> detachedListener = (_, _, detached) -> onDetached(detached);
    private final ChangeListener<NetworkStructureChange> structureListener = (_, _, change) -> onStructureChange(change);
    private final ChangeListener<ObjectRenaming> renamedListener = (_, _, renaming) -> onRenamed(renaming);

    /**
     * A tab of its own, not in a window: its links all open in it.
     */
    public SceneModel(MainModel mainModel) {
        this(mainModel, (source, route, _) -> source.navigate(route));
    }

    public SceneModel(MainModel mainModel, Navigator navigator) {
        this.mainModel = Objects.requireNonNull(mainModel);
        this.navigator = Objects.requireNonNull(navigator);
        mainModel.getNetworks().addListener(networksListener);
        mainModel.detachedNetworksProperty().addListener(detachedListener);
        mainModel.structureChangeProperty().addListener(structureListener);
        mainModel.objectRenamedProperty().addListener(renamedListener);
        if (!mainModel.getNetworks().isEmpty()) {
            setNetwork(mainModel.getNetworks().getFirst());
        }
    }

    /**
     * Starts from the network and diagram settings of {@code other}, the tab this one is opened from.
     */
    public void copySettings(SceneModel other) {
        setNetwork(other.getNetwork());
        diagramZoom.set(other.diagramZoom.get());
        diagramFitToScreen.set(other.diagramFitToScreen.get());
        diagramAreaDepth.set(other.diagramAreaDepth.get());
    }

    public void dispose() {
        mainModel.getNetworks().removeListener(networksListener);
        mainModel.detachedNetworksProperty().removeListener(detachedListener);
        mainModel.structureChangeProperty().removeListener(structureListener);
        mainModel.objectRenamedProperty().removeListener(renamedListener);
        // no longer told of removed networks, while a notification of a computation it ran may still use it
        setNetwork(null);
    }

    /**
     * The dialogs shown over the tab's page, the last opened last.
     */
    ObservableList<TabDialog<?>> getDialogs() {
        return dialogs;
    }

    /**
     * Closes the dialogs without result: what they are about is no longer shown.
     */
    public void dismissDialogs() {
        while (!dialogs.isEmpty()) {
            dialogs.getLast().close(null);
        }
    }

    public MainModel getMainModel() {
        return mainModel;
    }

    public NavigationHistory getHistory() {
        return history;
    }

    /**
     * The network this tab shows: a root network or a subnetwork, null if none.
     */
    public Network getNetwork() {
        return network.get();
    }

    public ReadOnlyObjectProperty<Network> networkProperty() {
        return network.getReadOnlyProperty();
    }

    public void setNetwork(Network newNetwork) {
        implicitlySelectedRoot = null;
        NetworkStudy study = newNetwork == null ? null : mainModel.getStudy(newNetwork);
        networkBusy.unbind();
        searchIndexState.unbind();
        if (study == null) {
            networkBusy.set(false);
            searchIndexState.set(NetworkSearchIndex.State.NOT_BUILT);
        } else {
            networkBusy.bind(study.busyProperty());
            searchIndexState.bind(study.searchIndexStateProperty(newNetwork));
        }
        network.set(newNetwork);
    }

    /**
     * Whether the tab's network is busy (see {@link MainModel#markBusy}): the UI must not edit it meanwhile.
     */
    public ReadOnlyBooleanProperty networkBusyProperty() {
        return networkBusy.getReadOnlyProperty();
    }

    public ReadOnlyObjectProperty<NetworkSearchIndex.State> searchIndexStateProperty() {
        return searchIndexState.getReadOnlyProperty();
    }

    public Routes routes() {
        return mainModel.getRoutes();
    }

    /**
     * Navigates this tab to {@code route}.
     */
    public void navigate(Route route) {
        history.navigate(inNetworkToShow(route));
    }

    /**
     * Opens {@code route} in this tab, another or another window.
     */
    public void open(Route route, OpenTarget target) {
        navigator.open(this, route, target);
    }

    /**
     * Adds {@code route} to the history without navigating, for a container or inner tab selected in the view itself.
     */
    public void record(Route route) {
        history.navigate(inNetworkToShow(route), false);
    }

    /**
     * Remembers the row of {@code object} selected in the current page's table: coming back shows it.
     */
    public void selectRow(Identifiable<?> object) {
        Route current = history.getCurrent();
        if (current != null && object.getNetwork() == rootNetworkOf(current)) {
            history.replaceCurrent(routes().selecting(current, object));
        }
    }

    private Network rootNetworkOf(Route route) {
        Network shown = routes().networkOf(route);
        return shown == null ? null : shown.getNetwork();
    }

    /**
     * Opens {@code route} from the row of {@code object}, which clicking a link doesn't select.
     */
    public void openFromRow(Identifiable<?> object, Route route, OpenTarget target) {
        if (target.equals(OpenTarget.CURRENT_TAB)) {
            selectRow(object);
        }
        open(route, target);
    }

    /**
     * Selects the network of {@code route}, which the tab is about to show, if it has one.
     */
    public void selectNetworkOf(Route route) {
        Network target = routes().networkOf(route);
        Network previous = getNetwork();
        if (target != null && target != previous) {
            setNetwork(target);
            // a root network selected to show its own equipment, from one of its subnetworks
            boolean implicitRoot = !routes().asksForNetwork(route) && previous != null && previous.getNetwork() == target;
            implicitlySelectedRoot = implicitRoot ? target : null;
        }
    }

    // A route asking for a network gets it. One to an equipment or container is built with the equipment's own network:
    // within the selected root network, the selection stays where the user put it - a root network, which shows its
    // subnetworks' equipment too, or a subnetwork - except to show equipment held by the root network (e.g. a tie line
    // between two subnetworks), only shown with the root network selected, or by another subnetwork. A root network
    // selected that way, not asked by the user, is left again for the subnetwork of the next equipment navigated to.
    private Route inNetworkToShow(Route route) {
        Network target = routes().networkOf(route);
        Network selected = getNetwork();
        boolean selectedShowsIt = target != null && !routes().asksForNetwork(route)
                && selected == target.getNetwork() && selected != implicitlySelectedRoot;
        return selectedShowsIt ? routes().in(route, selected) : route;
    }

    private void onNetworksChange(ListChangeListener.Change<? extends Network> change) {
        while (change.next()) {
            // the tab's network can be a subnetwork of the removed root network
            if (getNetwork() != null && change.getRemoved().contains(getNetwork().getNetwork())) {
                dismissDialogs();
                setNetwork(null);
            }
            if (getNetwork() == null && !change.getAddedSubList().isEmpty()) {
                setNetwork(change.getAddedSubList().getFirst());
            }
        }
        forgetDeadRoutes();
    }

    private void onDetached(Map<Network, Network> detached) {
        if (detached.containsKey(getNetwork())) {
            setNetwork(detached.get(getNetwork()));
        }
        forgetDeadRoutes();
    }

    private void onStructureChange(NetworkStructureChange change) {
        if (change != null && !change.removed().isEmpty()) {
            forgetDeadRoutes();
        }
    }

    private void onRenamed(ObjectRenaming renaming) {
        if (renaming != null) {
            history.update(route -> routes().renamed(route, renaming), this::home);
        }
    }

    // a page keeps what it still shows: a table without its removed row, the networks page without its closed network
    private void forgetDeadRoutes() {
        history.update(route -> {
            Route surviving = routes().surviving(route);
            return surviving == null && routes().pageOf(route) == Page.NETWORKS ? home() : surviving;
        }, this::home);
    }

    private Route home() {
        return routes().page(Page.NETWORKS, getNetwork());
    }

    public DoubleProperty diagramZoomProperty() {
        return diagramZoom;
    }

    public BooleanProperty diagramFitToScreenProperty() {
        return diagramFitToScreen;
    }

    /**
     * Whether the substations page, opened on a container, shows its tree: not until this tab did.
     */
    public boolean isTreeShown() {
        return treeShown;
    }

    public void setTreeShown(boolean treeShown) {
        this.treeShown = treeShown;
    }

    public IntegerProperty diagramAreaDepthProperty() {
        return diagramAreaDepth;
    }
}
