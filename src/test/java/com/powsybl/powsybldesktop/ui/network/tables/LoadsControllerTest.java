/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Load;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.TopologyKind;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkChanges;
import com.powsybl.powsybldesktop.navigation.ContainerNavigationState;
import com.powsybl.powsybldesktop.navigation.NavigationEvent;
import com.powsybl.powsybldesktop.navigation.NavigationType;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class LoadsControllerTest extends AbstractHeadlessApplicationTest {

    private final Network network = IeeeCdfNetworkFactory.create14();

    private LoadsController controller;
    private MainModel mainModel;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/network/tables/loads-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();

        mainModel = new MainModel();
        mainModel.addNetwork(network);
        mainModel.setNetwork(network);
        controller.setSceneModel(SceneModel.main(mainModel));

        stage.setScene(new Scene(root));
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(controller::dispose);
    }

    private Load load(String id) {
        return network.getLoad(id);
    }

    private int rowOf(Load load) {
        return controller.currentItems.indexOf(load);
    }

    private Object cellValue(TableColumn<Load, ?> column, int row) {
        return column.getCellObservableValue(row).getValue();
    }

    private Node cellGraphic(TableColumn<Load, Load> column, int row) {
        TableCell<Load, Load> cell = (TableCell<Load, Load>) column.getCellFactory().call(column);
        cell.updateTableView(controller.loadsTableView);
        cell.updateTableColumn(column);
        cell.updateIndex(row);
        return cell.getGraphic();
    }

    private static <S, T> void fireEditCommit(TableView<S> tableView, TableColumn<S, T> column, int row, T newValue) {
        TablePosition<S, T> position = new TablePosition<>(tableView, row, column);
        column.getOnEditCommit().handle(new TableColumn.CellEditEvent<>(tableView, position, TableColumn.editCommitEvent(), newValue));
    }

    @Test
    void tableContainsAllLoadsSortedByName() {
        List<Load> expected = network.getLoadStream()
                .sorted(Comparator.comparing(Identifiable::getNameOrId))
                .toList();
        assertEquals(expected, controller.currentItems);
        assertEquals(expected.size(), controller.loadsTableView.getItems().size());
    }

    @Test
    void cellValueFactoriesReadTheExpectedFields() {
        Load load = load("B2-L");
        VoltageLevel voltageLevel = load.getTerminal().getVoltageLevel();
        int row = rowOf(load);

        assertEquals(load.getNameOrId(), cellValue(controller.nameColumn, row));
        assertEquals(load.getP0(), ((Double) cellValue(controller.p0Column, row)).doubleValue());
        assertEquals(load.getQ0(), ((Double) cellValue(controller.q0Column, row)).doubleValue());

        Hyperlink voltageLevelLink = (Hyperlink) cellGraphic(controller.voltageLevelColumn, row);
        assertEquals(voltageLevel.getNameOrId(), voltageLevelLink.getText());

        Hyperlink substationLink = (Hyperlink) cellGraphic(controller.substationColumn, row);
        assertEquals(voltageLevel.getSubstation().orElseThrow().getNameOrId(), substationLink.getText());
    }

    @Test
    void substationColumnIsNullForALoadInAVoltageLevelWithoutSubstation() {
        VoltageLevel voltageLevel = network.newVoltageLevel()
                .setId("VL_NO_SUBSTATION")
                .setNominalV(400)
                .setTopologyKind(TopologyKind.BUS_BREAKER)
                .add();
        voltageLevel.getBusBreakerView().newBus().setId("BUS_NO_SUBSTATION").add();
        Load load = voltageLevel.newLoad()
                .setId("L_NO_SUBSTATION")
                .setBus("BUS_NO_SUBSTATION")
                .setConnectableBus("BUS_NO_SUBSTATION")
                .setP0(10)
                .setQ0(5)
                .add();

        interact(() -> mainModel.setUpdate());

        assertNull(cellGraphic(controller.substationColumn, rowOf(load)));
    }

    @Test
    void togglingConnectedCheckBoxDisconnectsAndReconnectsLoad() {
        Load load = load("B2-L");
        CheckBox checkBox = (CheckBox) cellGraphic(controller.connectedColumn, rowOf(load));
        assertTrue(load.getTerminal().isConnected());

        interact(checkBox::fire);
        assertFalse(load.getTerminal().isConnected());

        interact(checkBox::fire);
        assertTrue(load.getTerminal().isConnected());
    }

    @Test
    void p0AndQ0EditCommitUpdateLoad() {
        Load load = load("B2-L");
        int row = rowOf(load);

        interact(() -> fireEditCommit(controller.loadsTableView, controller.p0Column, row, 123.0));
        assertEquals(123.0, load.getP0());

        interact(() -> fireEditCommit(controller.loadsTableView, controller.q0Column, row, 45.0));
        assertEquals(45.0, load.getQ0());
    }

    @Test
    void editingIsLockedWhileTheNetworkIsBusy() {
        Load load = load("B2-L");
        Runnable[] release = new Runnable[1];
        interact(() -> release[0] = mainModel.markBusy(network));
        TableCell<Load, Load> connectedCell = connectedCell(rowOf(load));

        assertFalse(controller.loadsTableView.isEditable());
        assertTrue(connectedCell.isDisabled(), "custom editors, e.g. the connected check box, follow the table's editable state");

        interact(release[0]);
        assertTrue(controller.loadsTableView.isEditable());
        assertFalse(connectedCell.isDisabled());
    }

    private TableCell<Load, Load> connectedCell(int row) {
        TableCell<Load, Load> cell = (TableCell<Load, Load>) controller.connectedColumn.getCellFactory().call(controller.connectedColumn);
        cell.updateTableView(controller.loadsTableView);
        cell.updateTableColumn(controller.connectedColumn);
        cell.updateIndex(row);
        return cell;
    }

    @Test
    void p0FieldRejectsUnparsableTextAndAppliesNumbers() {
        Load load = load("B3-L");
        double p0 = load.getP0();

        // looked up again after each edit: a layout pass may hand the cell to another row
        interact(() -> enter(p0Field(load), "1,5"));
        assertEquals(p0, load.getP0());
        assertEquals(String.format(Locale.ROOT, "%.1f", p0), p0Field(load).getText());

        interact(() -> enter(p0Field(load), " 12.5 "));
        assertEquals(12.5, load.getP0());
        assertEquals("12.5", p0Field(load).getText());
    }

    @Test
    void appliedEditUpdatesTheNetworkForTheOtherViews() {
        Load load = load("B3-L");
        Instant before = mainModel.updateProperty().get();

        interact(() -> enter(p0Field(load), "x"));
        assertEquals(before, mainModel.updateProperty().get(), "a rejected edit changes nothing");

        interact(() -> enter(p0Field(load), "7.5"));
        assertNotEquals(before, mainModel.updateProperty().get());
        assertEquals(load.getTerminal().getVoltageLevel(), mainModel.getUpdatedVoltageLevel());
    }

    @Test
    void editedRowStaysInPlaceInATableSortedByTheEditedColumn() {
        interact(() -> controller.loadsTableView.getSortOrder().setAll(controller.p0Column));
        Load first = controller.loadsTableView.getItems().getFirst();

        interact(() -> enter(p0Field(first), "9999"));
        assertEquals(9999.0, first.getP0());
        assertEquals(first, controller.loadsTableView.getItems().getFirst());
    }

    @Test
    void updateKeepsTheFieldBeingTypedIn() {
        Load load = load("B3-L");
        double p0 = load.getP0();
        TextField field = p0Field(load);
        interact(() -> {
            field.requestFocus();
            field.setText("55");
        });

        interact(() -> mainModel.setUpdate());
        assertTrue(p0Field(load).isFocused());
        assertEquals("55", p0Field(load).getText());
        assertEquals(p0, load.getP0(), "not committed by the update");
    }

    @Test
    void structureChangeReloadsTheRows() {
        Load load = load("B3-L");

        interact(() -> NetworkChanges.remove(mainModel, load));
        assertFalse(controller.loadsTableView.getItems().stream().anyMatch(item -> item.getId().equals("B3-L")));
    }

    // the field shown in the table: its error popup needs a window
    private TextField p0Field(Load load) {
        int row = controller.loadsTableView.getItems().indexOf(load);
        return controller.loadsTableView.lookupAll(".cell-text-field").stream()
                .filter(node -> node.getParent() instanceof TableCell<?, ?> cell && cell.getTableColumn() == controller.p0Column && cell.getIndex() == row)
                .map(TextField.class::cast)
                .findFirst().orElseThrow();
    }

    private static void enter(TextField field, String text) {
        field.setText(text);
        field.getOnAction().handle(new ActionEvent());
    }

    @Test
    void goToLoadSelectsAndClearsSelection() {
        Load load = load("B3-L");
        int row = rowOf(load);

        interact(() -> controller.goToLoad(load));
        List<TablePosition> selectedCells = controller.loadsTableView.getSelectionModel().getSelectedCells();
        assertEquals(1, selectedCells.size());
        assertEquals(row, selectedCells.getFirst().getRow());

        interact(() -> controller.goToLoad(null));
        assertTrue(controller.loadsTableView.getSelectionModel().getSelectedCells().isEmpty());
    }

    @Test
    void goToLoadSelectsCorrectRowWhenTableIsSorted() {
        Load load = load("B3-L");

        interact(() -> {
            controller.nameColumn.setSortType(TableColumn.SortType.DESCENDING);
            controller.loadsTableView.getSortOrder().setAll(controller.nameColumn);
        });
        int sortedRow = controller.loadsTableView.getItems().indexOf(load);
        assertTrue(sortedRow != rowOf(load), "test setup should produce a different row than the unsorted order");

        interact(() -> controller.goToLoad(load));

        List<TablePosition> selectedCells = controller.loadsTableView.getSelectionModel().getSelectedCells();
        assertEquals(1, selectedCells.size());
        assertEquals(sortedRow, selectedCells.getFirst().getRow());
    }

    @Test
    void clickingVoltageLevelLinkNavigatesToIt() {
        Load load = load("B4-L");
        VoltageLevel voltageLevel = load.getTerminal().getVoltageLevel();
        Hyperlink link = (Hyperlink) cellGraphic(controller.voltageLevelColumn, rowOf(load));

        interact(link::fire);

        NavigationEvent event = mainModel.getNavigationHistory().currentEventProperty().getValue();
        assertEquals(NavigationType.SUBSTATIONS, event.navigationType());
        assertEquals(voltageLevel, ((ContainerNavigationState) event.state()).getContainer());
    }

    @Test
    void clickingSubstationLinkNavigatesToIt() {
        Load load = load("B4-L");
        Substation substation = load.getTerminal().getVoltageLevel().getSubstation().orElseThrow();
        Hyperlink link = (Hyperlink) cellGraphic(controller.substationColumn, rowOf(load));

        interact(link::fire);

        NavigationEvent event = mainModel.getNavigationHistory().currentEventProperty().getValue();
        assertEquals(NavigationType.SUBSTATIONS, event.navigationType());
        assertEquals(substation, ((ContainerNavigationState) event.state()).getContainer());
    }
}
