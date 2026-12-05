/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Generator;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.TopologyKind;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.iidm.network.regulation.RegulationMode;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.navigation.ContainerNavigationState;
import com.powsybl.powsybldesktop.navigation.NavigationEvent;
import com.powsybl.powsybldesktop.navigation.NavigationType;
import com.powsybl.powsybldesktop.ui.controls.CopyButtons;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.control.TableView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class GeneratorsControllerTest extends AbstractHeadlessApplicationTest {

    private final Network network = IeeeCdfNetworkFactory.create14();

    private GeneratorsController controller;
    private MainModel mainModel;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/network/tables/generators-view.fxml"), Messages.bundle());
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

    private Generator generator(String id) {
        return network.getGenerator(id);
    }

    private int rowOf(Generator generator) {
        return controller.currentItems.indexOf(generator);
    }

    private Object cellValue(TableColumn<Generator, ?> column, int row) {
        return column.getCellObservableValue(row).getValue();
    }

    private Node cellGraphic(TableColumn<Generator, Generator> column, int row) {
        TableCell<Generator, Generator> cell = (TableCell<Generator, Generator>) column.getCellFactory().call(column);
        cell.updateTableView(controller.generatorsTableView);
        cell.updateTableColumn(column);
        cell.updateIndex(row);
        return cell.getGraphic();
    }

    private static <S, T> void fireEditCommit(TableView<S> tableView, TableColumn<S, T> column, int row, T newValue) {
        TablePosition<S, T> position = new TablePosition<>(tableView, row, column);
        column.getOnEditCommit().handle(new TableColumn.CellEditEvent<>(tableView, position, TableColumn.editCommitEvent(), newValue));
    }

    @Test
    void resultColumnIsFirstFittedToHoldSixCharactersWhileNaN() {
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(network.getGeneratorStream().allMatch(generator -> Double.isNaN(generator.getTerminal().getI())));
        // its header alone ("I") would be narrower; measured in the cells' own font, which differs by platform
        TableCell<?, ?> cell = controller.generatorsTableView.lookupAll(".table-cell").stream()
                .map(TableCell.class::cast).filter(c -> c.getTableColumn() == controller.iColumn)
                .findFirst().orElseThrow();
        Text sample = new Text("-000.0");
        sample.setFont(cell.getFont());
        double sampleWidth = sample.getLayoutBounds().getWidth();
        assertTrue(controller.iColumn.getWidth() > sampleWidth, () -> controller.iColumn.getWidth() + " <= " + sampleWidth);
    }

    @Test
    void rowContextMenuNamesTheTablesCreationsAsNew() {
        rightClickOn(lookup(".table-row-cell").nth(0).queryAs(Node.class));

        List<MenuItem> items = controller.generatorsTableView.getContextMenu().getItems();
        String generatorItem = Messages.get("edit.menu.newKind", Messages.get("desktop.common.equipment.generator") + "…");
        assertTrue(items.stream().anyMatch(item -> generatorItem.equals(item.getText())));
        interact(() -> controller.generatorsTableView.getContextMenu().hide());
    }

    @Test
    void nameCellCopiesIdAndName() {
        Button copy = (Button) controller.generatorsTableView.lookupAll("." + CopyButtons.NON_EDITING_BUTTON).stream()
                .filter(button -> Messages.get("desktop.common.action.copyToClipboard").equals(((Button) button).getTooltip().getText()))
                .findFirst().orElseThrow();
        Node node = copy;
        while (!(node instanceof TableCell<?, ?> cell)) {
            node = node.getParent();
        }
        Generator generator = (Generator) cell.getTableRow().getItem();
        generator.setName(null);
        // no name: copied at once
        interact(copy::fire);
        assertEquals(generator.getId(), clipboardString());
        interact(() -> {
            generator.setName("Generator 1");
            copy.fire();
        });
        assertTrue(copy.getContextMenu().isShowing());
        interact(() -> copy.getContextMenu().getItems().getLast().fire());
        assertEquals("Generator 1", clipboardString());
        interact(() -> copy.getContextMenu().getItems().getFirst().fire());
        assertEquals(generator.getId(), clipboardString());
    }

    @Test
    void tableContainsAllGeneratorsSortedByName() {
        List<Generator> expected = network.getGeneratorStream()
                .sorted(Comparator.comparing(Identifiable::getNameOrId))
                .toList();
        assertEquals(expected, controller.currentItems);
        assertEquals(expected.size(), controller.generatorsTableView.getItems().size());
    }

    @Test
    void cellValueFactoriesReadTheExpectedFields() {
        Generator generator = generator("B1-G");
        VoltageLevel voltageLevel = generator.getTerminal().getVoltageLevel();
        int row = rowOf(generator);

        assertEquals(generator.getNameOrId(), cellValue(controller.nameColumn, row));
        assertEquals(generator.getTargetP(), ((Double) cellValue(controller.targetPColumn, row)).doubleValue());

        Hyperlink voltageLevelLink = (Hyperlink) cellGraphic(controller.voltageLevelColumn, row);
        assertEquals(voltageLevel.getNameOrId(), voltageLevelLink.getText());

        Hyperlink substationLink = (Hyperlink) cellGraphic(controller.substationColumn, row);
        assertEquals(voltageLevel.getSubstation().orElseThrow().getNameOrId(), substationLink.getText());
    }

    @Test
    void substationColumnIsNullForAGeneratorInAVoltageLevelWithoutSubstation() {
        VoltageLevel voltageLevel = network.newVoltageLevel()
                .setId("VL_NO_SUBSTATION")
                .setNominalV(400)
                .setTopologyKind(TopologyKind.BUS_BREAKER)
                .add();
        voltageLevel.getBusBreakerView().newBus().setId("BUS_NO_SUBSTATION").add();
        Generator generator = voltageLevel.newGenerator()
                .setId("G_NO_SUBSTATION")
                .setBus("BUS_NO_SUBSTATION")
                .setConnectableBus("BUS_NO_SUBSTATION")
                .setTargetP(50)
                .setLocalTargetQ(0)
                .setMinP(0)
                .setMaxP(100)
                .add();

        interact(() -> mainModel.setUpdate());

        assertNull(cellGraphic(controller.substationColumn, rowOf(generator)));
    }

    @Test
    void togglingConnectedCheckBoxDisconnectsAndReconnectsGenerator() {
        Generator generator = generator("B1-G");
        CheckBox checkBox = (CheckBox) cellGraphic(controller.connectedColumn, rowOf(generator));
        assertTrue(generator.getTerminal().isConnected());

        interact(checkBox::fire);
        assertFalse(generator.getTerminal().isConnected());

        interact(checkBox::fire);
        assertTrue(generator.getTerminal().isConnected());
    }

    @Test
    void regulationModeEditCommitUpdatesGenerator() {
        Generator generator = generator("B1-G");
        int row = rowOf(generator);
        assertEquals(RegulationMode.VOLTAGE, cellValue(controller.regulationModeColumn, row));
        // a regulating generator without a remote terminal only accepts the voltage mode
        generator.getVoltageRegulation().setRegulating(false);

        interact(() -> fireEditCommit(controller.generatorsTableView, controller.regulationModeColumn, row, RegulationMode.REACTIVE_POWER));

        assertEquals(RegulationMode.REACTIVE_POWER, generator.getVoltageRegulation().getMode());
    }

    @Test
    void targetPEditCommitUpdatesGenerator() {
        Generator generator = generator("B1-G");
        int row = rowOf(generator);

        interact(() -> fireEditCommit(controller.generatorsTableView, controller.targetPColumn, row, 123.0));

        assertEquals(123.0, generator.getTargetP());
    }

    @Test
    void goToGeneratorSelectsAndClearsSelection() {
        Generator generator = generator("B2-G");
        int row = rowOf(generator);

        interact(() -> controller.goToGenerator(generator));
        List<TablePosition> selectedCells = controller.generatorsTableView.getSelectionModel().getSelectedCells();
        assertEquals(1, selectedCells.size());
        assertEquals(row, selectedCells.getFirst().getRow());

        interact(() -> controller.goToGenerator(null));
        assertTrue(controller.generatorsTableView.getSelectionModel().getSelectedCells().isEmpty());
    }

    @Test
    void goToGeneratorSelectsCorrectRowWhenTableIsSorted() {
        Generator generator = generator("B1-G");

        interact(() -> {
            controller.nameColumn.setSortType(TableColumn.SortType.DESCENDING);
            controller.generatorsTableView.getSortOrder().setAll(controller.nameColumn);
        });
        int sortedRow = controller.generatorsTableView.getItems().indexOf(generator);
        assertTrue(sortedRow != rowOf(generator), "test setup should produce a different row than the unsorted order");

        interact(() -> controller.goToGenerator(generator));

        List<TablePosition> selectedCells = controller.generatorsTableView.getSelectionModel().getSelectedCells();
        assertEquals(1, selectedCells.size());
        assertEquals(sortedRow, selectedCells.getFirst().getRow());
    }

    @Test
    void clickingVoltageLevelLinkNavigatesToIt() {
        Generator generator = generator("B3-G");
        VoltageLevel voltageLevel = generator.getTerminal().getVoltageLevel();
        Hyperlink link = (Hyperlink) cellGraphic(controller.voltageLevelColumn, rowOf(generator));

        interact(link::fire);

        NavigationEvent event = mainModel.getNavigationHistory().currentEventProperty().getValue();
        assertEquals(NavigationType.SUBSTATIONS, event.navigationType());
        assertEquals(voltageLevel, ((ContainerNavigationState) event.state()).getContainer());
    }

    @Test
    void clickingSubstationLinkNavigatesToIt() {
        Generator generator = generator("B3-G");
        Substation substation = generator.getTerminal().getVoltageLevel().getSubstation().orElseThrow();
        Hyperlink link = (Hyperlink) cellGraphic(controller.substationColumn, rowOf(generator));

        interact(link::fire);

        NavigationEvent event = mainModel.getNavigationHistory().currentEventProperty().getValue();
        assertEquals(NavigationType.SUBSTATIONS, event.navigationType());
        assertEquals(substation, ((ContainerNavigationState) event.state()).getContainer());
    }
}
