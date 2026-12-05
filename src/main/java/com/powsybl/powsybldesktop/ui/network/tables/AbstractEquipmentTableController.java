/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.iidm.network.Container;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.limitscaling.LimitScalings;
import com.powsybl.powsybldesktop.navigation.ContainerNavigationState;
import com.powsybl.powsybldesktop.navigation.NavigationEvent;
import com.powsybl.powsybldesktop.navigation.NavigationType;
import com.powsybl.powsybldesktop.parameters.GuiParameters;
import com.powsybl.powsybldesktop.search.NetworkSearch;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.controls.TableAutoFitLimiter;
import com.powsybl.powsybldesktop.ui.form.TableColumnSupport;
import com.powsybl.powsybldesktop.ui.network.search.SearchBoxController;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.violations.Loading;
import com.powsybl.powsybldesktop.violations.NetworkViolations;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Shared behaviour of every flat "one row per equipment of a given kind in the network" table controller
 * (Generators, Loads, Lines, Transformers, ...): sorted/searchable data loading, the substation/voltage
 * level link columns, and row-selection helpers. A concrete subclass only supplies its own column
 * configuration (its {@code initialize()} still does that) and the hooks below.
 * <p>
 * A table is either standalone (its own toolbar view, listing the whole network, container links always
 * clickable) or embedded in {@link com.powsybl.powsybldesktop.network.SubstationsController}'s tabs, once
 * {@link #setContainer(Container)} has been called at least once: rows are then filtered to one
 * substation/voltage level, and - unless {@link #disableContainerLinks()} says otherwise - the substation/
 * voltage level cells render as plain text instead of a link, since navigating to the container we're
 * already positioned on there would be redundant.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
abstract class AbstractEquipmentTableController<T extends Identifiable<?>> extends AbstractDisposableController implements EmbeddableEquipmentTable {

    // the load flow result columns (P, Q, I, V magnitude and angle), by fx:id: NaN (shown empty) until computed, so
    // first fitted to hold 6 characters, sign and decimal separator included
    private static final Set<String> RESULT_COLUMN_IDS = Set.of("pColumn", "qColumn", "iColumn", "vColumn", "angleColumn",
            "pBoundaryColumn", "qBoundaryColumn", "iBoundaryColumn", "vBoundaryColumn", "angleBoundaryColumn",
            "pNetColumn", "qNetColumn", "iNetColumn");
    private static final String RESULT_FIT_SAMPLE = "-000.0";

    protected SceneModel sceneModel;
    protected MainModel mainModel;

    private final ObservableList<T> data = FXCollections.observableArrayList();
    private List<T> allSorted = List.of();
    protected List<T> currentItems = List.of();
    private Container<?> scopeContainer;
    private boolean filtering;

    abstract TableView<T> tableView();

    abstract SearchBoxController searchBox();

    abstract EnumSet<NetworkSearch.Kind> searchKinds();

    /**
     * Every instance of this table's equipment kind in {@code network}, unsorted and unfiltered - what
     * a standalone table lists in full.
     */
    abstract Stream<T> networkItems(Network network);

    /**
     * The voltage level(s) {@code item} touches - one for single-terminal equipment, two or three for
     * multi-terminal equipment (lines, tie lines, transformers) - used to resolve which substation/
     * voltage level it belongs to.
     */
    abstract List<VoltageLevel> voltageLevelsOf(T item);

    /**
     * {@code match} as this table's own entity type, if it is one - the direct-hit case of a search match
     * (as opposed to a substation/voltage level match, resolved instead via {@link #firstItemIn}).
     */
    abstract Optional<T> asOwnEntity(Identifiable<?> match);

    abstract TableColumn<T, ?> nameColumn();

    abstract TableColumn<T, ?> substationColumn();

    abstract TableColumn<T, ?> voltageLevelColumn();

    /**
     * This table's own navigation event for {@code item}'s row, pushed (without notifying, see
     * {@link com.powsybl.powsybldesktop.navigation.NavigationHistory#navigate(NavigationEvent, boolean)}) just before a container link
     * navigates away from it (see {@link #containerCell}) - so that navigating back restores this exact
     * row instead of the table's default (unselected) state.
     */
    abstract NavigationEvent ownNavigationEvent(T item);

    /**
     * Whether the substation/voltage level link columns render as plain text once embedded (see class
     * doc). {@code true} by default; overridden to {@code false} by equipment that can span two
     * different substations/voltage levels (Lines, TieLines, HvdcLines, Transformers), where the far side stays a
     * useful link even when the near side is the container we're already positioned on.
     */
    protected boolean disableContainerLinks() {
        return true;
    }

    /**
     * The creation items of this table's kind(s), in {@code context}: the container the table is embedded in, else
     * the selected row's voltage level, else null. None by default.
     */
    protected List<MenuItem> creationItems(Container<?> context) {
        return List.of();
    }

    private Container<?> creationContext() {
        if (filtering) {
            return scopeContainer;
        }
        T selected = tableView().getSelectionModel().getSelectedItem();
        return selected == null ? null : voltageLevelsOf(selected).getFirst();
    }

    final void initializeTable() {
        tableView().getSelectionModel().setCellSelectionEnabled(true);
        SortedList<T> sorted = new SortedList<>(data);
        sorted.comparatorProperty().bind(tableView().comparatorProperty());
        tableView().setItems(sorted);
        TableAutoFitLimiter.install(tableView());
        tableView().getColumns().stream()
                .filter(column -> RESULT_COLUMN_IDS.contains(column.getId()))
                .forEach(column -> TableAutoFitLimiter.fitAtLeast(column, RESULT_FIT_SAMPLE));
        TableColumnSupport.onEditApplied(tableView(), this::onEdited);
    }

    /**
     * Whether the rows are other objects after any update, rather than only after a structure change: the bus tables'
     * buses, which IIDM computes anew after a topology change.
     */
    boolean rowsChangeOnUpdate() {
        return false;
    }

    // as a detail view's edits: an edit confined to one voltage level lets the search index refresh only its buses
    private void onEdited(T item) {
        List<VoltageLevel> voltageLevels = voltageLevelsOf(item);
        if (voltageLevels.size() == 1) {
            mainModel.setUpdate(voltageLevels.getFirst());
        } else {
            mainModel.setUpdate();
        }
    }

    @Override
    public void setSceneModel(SceneModel sceneModel) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        this.mainModel = sceneModel.getMainModel();
        // a table with editable columns stops editing while a background job uses its network (see MainModel.markBusy)
        if (tableView().isEditable()) {
            tableView().editableProperty().bind(mainModel.networkBusyProperty().not());
        }
        refreshAll();
        listenerManager.listen(sceneModel.networkProperty(), (_, _, _) -> refreshAll());
        listenerManager.listen(this.mainModel.structureChangeProperty(), (_, _, change) -> {
            if (change != null) {
                refreshAll();
            }
        });
        // An update leaves the rows the same objects: only the shown cells re-read them, which costs the visible rows
        // whatever the table's size, keeps the order (an edited row sorted by its column doesn't move away from its
        // field) and a field being typed in.
        listenerManager.listen(this.mainModel.updateProperty(), (_, _, _) -> {
            if (rowsChangeOnUpdate()) {
                refreshAll();
            } else {
                tableView().refresh();
            }
        });
        // for the decimal places, read by the cells on every render
        listenerManager.listen(this.mainModel.getParametersModel().guiParametersRevisionProperty(), (_, _, _) -> tableView().refresh());
        searchBox().bind(sceneModel, searchKinds(), this::onSearchMatch);
        TableEditActions.install(tableView(), sceneModel, () -> creationItems(creationContext()));
    }

    // read fresh: a parameters reset/import replaces the instance
    final GuiParameters guiParameters() {
        return mainModel.getParametersModel().getGuiParameters();
    }

    final StringConverter<Double> format(GuiParameters.Quantity quantity) {
        return TableColumnSupport.doubleFormat(this::guiParameters, quantity);
    }

    // cached by the root network's study, recomputed after a load flow run (see MainController.onLoadFlow)
    final NetworkViolations violations() {
        Network network = sceneModel == null ? null : sceneModel.getNetwork();
        return network == null ? NetworkViolations.EMPTY : mainModel.getStudy(network).getViolations();
    }

    final Loading loading(Identifiable<?> equipment) {
        return violations().getLoading(equipment.getId());
    }

    final void showFlowViolations(Window owner, Identifiable<?> equipment) {
        Network network = sceneModel.getNetwork();
        FlowViolationsDialog.show(owner, equipment, violations().getFlowViolations(equipment.getId()), guiParameters(),
                LimitScalings.limitsComputer(mainModel.getStudy(network).getEnabledLimitScalings()));
    }

    @Override
    public void setContainer(Container<?> container) {
        searchBox().hide();
        // already refreshed for this container by this table's own network/update listeners, which SubstationsController
        // registers before its own (that calls this method)
        if (filtering && container == scopeContainer) {
            return;
        }
        filtering = true;
        scopeContainer = container;
        refreshFiltered();
    }

    @Override
    public void goTo(Identifiable<?> equipment) {
        asOwnEntity(equipment).ifPresent(this::goToItem);
    }

    @Override
    public boolean hasRows() {
        return !currentItems.isEmpty();
    }

    /**
     * Whether this instance is embedded in {@link com.powsybl.powsybldesktop.network.SubstationsController}'s
     * tabs (see class doc) rather than its own standalone top-level view - used by a subclass's own
     * cross-navigation links (e.g. bus/breaker view to bus/branch view) to decide, like
     * {@link #containerCell}, whether this table has a navigation history entry of its own worth updating.
     */
    final boolean isEmbedded() {
        return filtering;
    }

    @Override
    public void dispose() {
        searchBox().dispose();
        super.dispose();
    }

    private void refreshAll() {
        Network network = sceneModel.getNetwork();
        // embedded: only the container's items are sorted, not the whole network's, on every update
        allSorted = network == null || filtering ? List.of() : networkItems(network)
                .sorted(Comparator.comparing(Identifiable::getNameOrId))
                .toList();
        refreshFiltered();
    }

    // not filtering (standalone): everything. Filtering with no container selected: nothing.
    private void refreshFiltered() {
        Network network = sceneModel.getNetwork();
        currentItems = !filtering ? allSorted
                : scopeContainer == null || network == null ? List.of()
                : networkItems(network)
                        .filter(item -> belongsTo(item, scopeContainer))
                        .sorted(Comparator.comparing(Identifiable::getNameOrId))
                        .toList();
        data.setAll(currentItems);
    }

    final boolean belongsTo(T item, Container<?> container) {
        List<VoltageLevel> voltageLevels = voltageLevelsOf(item);
        if (container instanceof VoltageLevel voltageLevel) {
            return voltageLevels.contains(voltageLevel);
        }
        if (container instanceof Substation substation) {
            return voltageLevels.stream().anyMatch(vl -> vl.getSubstation().map(substation::equals).orElse(false));
        }
        return false;
    }

    final T firstItemIn(Container<?> container) {
        return currentItems.stream().filter(item -> belongsTo(item, container)).findFirst().orElse(null);
    }

    final void selectInTable(T item, TableColumn<T, ?> column) {
        int row = item == null ? -1 : tableView().getItems().indexOf(item);
        if (row < 0) {
            tableView().getSelectionModel().clearSelection();
        } else {
            tableView().getSelectionModel().clearAndSelect(row, column);
            tableView().scrollTo(row);
        }
    }

    final void goToItem(T item) {
        selectInTable(item, nameColumn());
    }

    final Node containerCell(Container<?> container, T item) {
        if (filtering && disableContainerLinks()) {
            return new Label(container.getNameOrId());
        }
        Hyperlink link = new Hyperlink(container.getNameOrId());
        link.getStyleClass().add("container-link");
        link.setOnAction(_ -> {
            // only when standalone (not embedded in SubstationsController, see class doc): leaving this
            // table's own row selection in history is meaningless for an embedded instance, which has no
            // navigation history entry of its own to update
            if (!filtering) {
                sceneModel.record(ownNavigationEvent(item));
            }
            sceneModel.navigate(NavigationEvent.create(NavigationType.SUBSTATIONS, ContainerNavigationState.create(container)));
        });
        return link;
    }

    private void onSearchMatch(Identifiable<?> match) {
        asOwnEntity(match).ifPresentOrElse(
                item -> selectInTable(item, nameColumn()),
                () -> {
                    TableColumn<T, ?> column = match instanceof VoltageLevel ? voltageLevelColumn() : substationColumn();
                    selectInTable(firstItemIn(NetworkSearch.containerOf(match)), column);
                });
    }
}
