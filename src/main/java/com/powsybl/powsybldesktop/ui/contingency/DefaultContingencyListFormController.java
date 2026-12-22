/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.contingency;

import com.powsybl.commons.PowsyblException;
import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.ContingencyBuilder;
import com.powsybl.contingency.ContingencyElement;
import com.powsybl.contingency.ContingencyElementType;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.contingency.ContingencyElementRow;
import com.powsybl.powsybldesktop.contingency.ContingencyElements;
import com.powsybl.powsybldesktop.contingency.ContingencyNames;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.network.ElementCandidate;
import com.powsybl.powsybldesktop.ui.controls.FormGrid;
import com.powsybl.powsybldesktop.ui.form.CellFields;
import com.powsybl.powsybldesktop.ui.form.ElementPickerDialog;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.util.converter.DefaultStringConverter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Inline editor for a {@link DefaultContingencyList}: a master table of its explicit {@link Contingency} entries,
 * and (for the selected one) a nested table of its elements. Since both are immutable, every add/remove/edit
 * rebuilds the affected object(s) and pushes a whole new {@link DefaultContingencyList} via {@code onReplace}.
 * Contingencies and elements are typed in, or picked from the network ({@link ElementPickerDialog}, as the CRAC
 * view's contingencies): one contingency per element picked, or elements added to the selected contingency.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class DefaultContingencyListFormController {

    @FXML
    private GridPane nameGrid;

    @FXML
    private TextField nameField;

    @FXML
    private TableView<Contingency> contingenciesTableView;

    @FXML
    private TableColumn<Contingency, String> idColumn;

    @FXML
    private TableColumn<Contingency, String> elementsColumn;

    @FXML
    private Button addContingenciesFromNetworkButton;

    @FXML
    private Button removeContingencyButton;

    @FXML
    private TableView<ContingencyElementRow> elementsTableView;

    @FXML
    private TableColumn<ContingencyElementRow, ContingencyElementType> elementTypeColumn;

    @FXML
    private TableColumn<ContingencyElementRow, String> elementIdColumn;

    @FXML
    private TableColumn<ContingencyElementRow, String> elementNameColumn;

    @FXML
    private Button addElementButton;

    @FXML
    private Button addElementsFromNetworkButton;

    @FXML
    private Button removeElementButton;

    private final ObservableList<Contingency> contingencies = FXCollections.observableArrayList();
    private final ObservableList<ContingencyElementRow> elementRows = FXCollections.observableArrayList();

    private MainModel mainModel;
    private SceneModel sceneModel;
    private Network network;
    private Consumer<ContingencyList> onReplace;
    // Suppresses the master table's selection listener (bindElements) from resetting elementRows when the
    // selection-index change it's reacting to is this form's own in-place rebuild of the selected row, not a
    // genuine row change - same rationale as ContingenciesController.applyingReplace.
    private boolean applyingElementChange;
    // the ids of the network objects picked, given a title and the ids not to offer; replaced by a test
    Picker picker = this::pickFromNetwork;

    /**
     * Asks for the ids of network objects, but the excluded ones, and gives those picked, if any.
     */
    @FunctionalInterface
    interface Picker {
        void pick(String title, Set<String> excludedIds, Consumer<List<String>> onPicked);
    }

    @FXML
    private void initialize() {
        FormGrid.configure(nameGrid);
        FormGrid.addRow(nameGrid, new Label(Messages.get("desktop.common.column.name")), nameField);
        contingenciesTableView.setItems(contingencies);
        idColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(cellData.getValue().getId()));
        // by index: a renamed contingency is a new row
        CellFields.textColumn(idColumn, new DefaultStringConverter(), _ -> true, CellFields.RowKey.INDEX);
        idColumn.setOnEditCommit(event -> renameContingency(event.getRowValue(), event.getNewValue()));
        elementsColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(ContingencyNames.elementsSummary(cellData.getValue(), network)));
        removeContingencyButton.disableProperty().bind(contingenciesTableView.getSelectionModel().selectedItemProperty().isNull());
        contingenciesTableView.getSelectionModel().selectedItemProperty().addListener((_, _, newValue) -> bindElements(newValue));

        elementsTableView.setItems(elementRows);
        elementTypeColumn.setCellValueFactory(cellData -> cellData.getValue().typeProperty());
        CellFields.choiceColumn(elementTypeColumn, List.of(ContingencyElementType.values()), null);
        elementTypeColumn.setOnEditCommit(event -> {
            event.getRowValue().typeProperty().set(event.getNewValue());
            commitElements();
        });
        elementIdColumn.setCellValueFactory(cellData -> cellData.getValue().idProperty());
        CellFields.textColumn(elementIdColumn, new DefaultStringConverter(), _ -> true, CellFields.RowKey.ITEM);
        elementIdColumn.setOnEditCommit(event -> {
            event.getRowValue().idProperty().set(event.getNewValue());
            commitElements();
        });
        // again on every network change: the object renamed, removed or created (the binding observes them weakly)
        elementNameColumn.setCellValueFactory(cellData -> {
            ContingencyElementRow row = cellData.getValue();
            return mainModel == null ? Bindings.createStringBinding(() -> elementName(row.getId()), row.idProperty())
                    : Bindings.createStringBinding(() -> elementName(row.getId()), row.idProperty(), mainModel.updateProperty());
        });
        removeElementButton.disableProperty().bind(elementsTableView.getSelectionModel().selectedItemProperty().isNull());
        addElementButton.disableProperty().bind(contingenciesTableView.getSelectionModel().selectedItemProperty().isNull());
        addElementsFromNetworkButton.disableProperty().bind(contingenciesTableView.getSelectionModel().selectedItemProperty().isNull());

        nameField.setOnAction(_ -> commitContingencies());
        nameField.focusedProperty().addListener((_, _, isFocused) -> {
            if (Boolean.FALSE.equals(isFocused)) {
                commitContingencies();
            }
        });
    }

    public void setContingencyList(DefaultContingencyList list, SceneModel sceneModel, Network network, Consumer<ContingencyList> onReplace) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        this.mainModel = sceneModel.getMainModel();
        this.network = network;
        this.onReplace = onReplace;
        nameField.setText(list.getName());
        contingencies.setAll(list.getContingencies());
    }

    private void bindElements(Contingency contingency) {
        if (applyingElementChange) {
            return;
        }
        elementRows.setAll(contingency == null ? List.of() : toRows(contingency.getElements()));
    }

    private static List<ContingencyElementRow> toRows(List<ContingencyElement> elements) {
        return elements.stream().map(e -> new ContingencyElementRow(e.getType(), e.getId())).toList();
    }

    private void renameContingency(Contingency row, String newId) {
        int index = contingencies.indexOf(row);
        if (index < 0) {
            return;
        }
        if (newId == null || newId.isBlank()) {
            throw new PowsyblException(Messages.get("desktop.common.editError.mandatory"));
        }
        Contingency rebuilt = new Contingency(newId, row.getName().orElse(null), row.getElements());
        applyingElementChange = true;
        try {
            contingencies.set(index, rebuilt);
            if (contingenciesTableView.getSelectionModel().getSelectedItem() == row) {
                contingenciesTableView.getSelectionModel().select(rebuilt);
            }
        } finally {
            applyingElementChange = false;
        }
        commitContingencies();
    }

    private void commitElements() {
        Contingency selected = contingenciesTableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        int index = contingencies.indexOf(selected);
        if (index < 0) {
            return;
        }
        Contingency rebuilt = buildFromRows(selected, elementRows);
        applyingElementChange = true;
        try {
            contingencies.set(index, rebuilt);
            contingenciesTableView.getSelectionModel().select(rebuilt);
        } finally {
            applyingElementChange = false;
        }
        commitContingencies();
    }

    private void commitContingencies() {
        onReplace.accept(new DefaultContingencyList(nameField.getText(), List.copyOf(contingencies)));
    }

    @FXML
    private void onAddContingency() {
        Contingency created = new Contingency(uniqueId(), List.of());
        contingencies.add(created);
        contingenciesTableView.getSelectionModel().select(created);
        commitContingencies();
    }

    @FXML
    private void onRemoveContingency() {
        Contingency selected = contingenciesTableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        contingencies.remove(selected);
        commitContingencies();
    }

    @FXML
    private void onAddElement() {
        if (contingenciesTableView.getSelectionModel().getSelectedItem() == null) {
            return;
        }
        elementRows.add(new ContingencyElementRow(ContingencyElementType.LINE, ""));
    }

    @FXML
    private void onRemoveElement() {
        ContingencyElementRow selected = elementsTableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        elementRows.remove(selected);
        commitElements();
    }

    @FXML
    private void onAddContingenciesFromNetwork() {
        picker.pick(Messages.get("contingencies.defaultList.fromNetwork.contingencies.title"), Set.of(), this::addContingencies);
    }

    private void addContingencies(List<String> picked) {
        // in one change, and the ids taken tracked as they are: picking every element of a large network gives
        // a million contingencies or more
        Set<String> usedIds = contingencies.stream().map(Contingency::getId).collect(Collectors.toCollection(HashSet::new));
        List<Contingency> added = new ArrayList<>();
        for (String id : picked) {
            Identifiable<?> identifiable = network.getIdentifiable(id);
            if (identifiable != null) {
                added.add(new Contingency(uniqueId(id, usedIds), List.of(ContingencyElements.element(identifiable))));
            }
        }
        if (!added.isEmpty()) {
            contingencies.addAll(added);
            contingenciesTableView.getSelectionModel().select(contingencies.size() - 1);
            contingenciesTableView.scrollTo(contingencies.size() - 1);
            commitContingencies();
        }
    }

    @FXML
    private void onAddElementsFromNetwork() {
        Contingency selected = contingenciesTableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Set<String> present = elementRows.stream().map(ContingencyElementRow::getId).collect(Collectors.toSet());
        picker.pick(Messages.get("contingencies.defaultList.fromNetwork.elements.title", selected.getId()), present, picked -> {
            picked.stream()
                    .map(network::getIdentifiable)
                    .filter(Objects::nonNull)
                    .map(ContingencyElements::element)
                    .map(element -> new ContingencyElementRow(element.getType(), element.getId()))
                    .forEach(elementRows::add);
            commitElements();
        });
    }

    // read off the FX thread; switches, which outnumber everything else on a node-breaker network, only once asked for
    private void pickFromNetwork(String title, Set<String> excludedIds, Consumer<List<String>> onPicked) {
        new ElementPickerDialog(sceneModel, title,
                ElementPickerDialog.fromNetwork(mainModel, network, target -> ElementCandidate.of(ContingencyElements.candidates(target))),
                excludedIds, Set.of(ElementCandidate.switchKind())).onResult(onPicked).show();
    }

    // the network object's name, or a marker when it isn't in the network: the contingency is then invalid
    private String elementName(String id) {
        Identifiable<?> identifiable = id == null || id.isBlank() || network == null ? null : network.getIdentifiable(id);
        return identifiable == null ? Messages.get("contingencies.defaultList.missingElement") : identifiable.getNameOrId();
    }

    private String uniqueId() {
        Set<String> existingIds = contingencies.stream().map(Contingency::getId).collect(Collectors.toSet());
        int n = contingencies.size() + 1;
        String candidate;
        do {
            candidate = "contingency-" + n++;
        } while (existingIds.contains(candidate));
        return candidate;
    }

    // {@code base}, or suffixed with a number when another contingency of the list has that id; added to {@code usedIds}
    private static String uniqueId(String base, Set<String> usedIds) {
        String candidate = base;
        for (int n = 2; !usedIds.add(candidate); n++) {
            candidate = base + "-" + n;
        }
        return candidate;
    }

    private static Contingency buildFromRows(Contingency original, List<ContingencyElementRow> rows) {
        ContingencyBuilder builder = Contingency.builder(original.getId());
        original.getName().ifPresent(builder::addName);
        for (ContingencyElementRow row : rows) {
            addToBuilder(builder, row.getType(), row.getId());
        }
        return builder.build();
    }

    private static void addToBuilder(ContingencyBuilder builder, ContingencyElementType type, String elementId) {
        switch (type) {
            case GENERATOR -> builder.addGenerator(elementId);
            case STATIC_VAR_COMPENSATOR -> builder.addStaticVarCompensator(elementId);
            case SHUNT_COMPENSATOR -> builder.addShuntCompensator(elementId);
            case BRANCH -> builder.addBranch(elementId);
            case HVDC_LINE -> builder.addHvdcLine(elementId);
            case BUSBAR_SECTION -> builder.addBusbarSection(elementId);
            case DANGLING_LINE, BOUNDARY_LINE -> builder.addBoundaryLine(elementId);
            case LINE -> builder.addLine(elementId);
            case TWO_WINDINGS_TRANSFORMER -> builder.addTwoWindingsTransformer(elementId);
            case THREE_WINDINGS_TRANSFORMER -> builder.addThreeWindingsTransformer(elementId);
            case LOAD -> builder.addLoad(elementId);
            case SWITCH -> builder.addSwitch(elementId);
            case BATTERY -> builder.addBattery(elementId);
            case BUS -> builder.addBus(elementId);
            case TIE_LINE -> builder.addTieLine(elementId);
            case VOLTAGE_SOURCE_CONVERTER -> builder.addVoltageSourceConverter(elementId);
            case DC_LINE -> builder.addDcLine(elementId);
            case DC_GROUND -> builder.addDcGround(elementId);
            case DC_NODE -> builder.addDcNode(elementId);
        }
    }
}
