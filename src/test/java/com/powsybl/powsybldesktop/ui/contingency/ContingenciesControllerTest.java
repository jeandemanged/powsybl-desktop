/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.contingency;

import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.contingency.list.LineCriterionContingencyList;
import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Country;
import com.powsybl.iidm.network.Line;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.contingency.ContingencyListKind;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.controls.SearchableCheckComboBox;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class ContingenciesControllerTest extends AbstractHeadlessApplicationTest {

    private final Network network = IeeeCdfNetworkFactory.create14();
    private ContingenciesController controller;
    private MainModel mainModel;
    private Stage stage;

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/contingency/contingencies-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();

        mainModel = new MainModel();
        mainModel.addNetwork(network);
        mainModel.setNetwork(network);
        controller.setSceneModel(SceneModel.main(mainModel));

        Scene scene = new Scene(root);
        // as the app does: it sets the tables' skin, which fits and fills their columns
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/powsybl/powsybldesktop/styles.css")).toExternalForm());
        stage.setScene(scene);
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(controller::dispose);
    }

    // a change of the lists, then the instantiated contingencies, computed off the FX thread
    private void mutate(Runnable change) {
        interact(change);
        try {
            // a Service is read on the FX thread only
            WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> !WaitForAsyncUtils.asyncFx(controller::refreshing).get());
        } catch (TimeoutException e) {
            throw new AssertionError(e);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void aggregatesContingenciesAcrossAllSubListsWithoutDuplicates() {
        Line line = network.getLineStream().findFirst().orElseThrow();

        mutate(() -> {
            mainModel.getStudy(network).getContingencyLists().add(
                    new LineCriterionContingencyList("all-lines", null, null, List.of(), null));
            mainModel.getStudy(network).getContingencyLists().add(
                    new DefaultContingencyList("explicit", List.of(Contingency.line(line.getId()), Contingency.line("other"))));
        });

        // one Contingency per network line from the criterion list, plus the explicit entry that isn't one of them
        assertEquals(network.getLineCount() + 1, controller.contingenciesTableView.getItems().size());
    }

    @Test
    void anotherNetworkShownDoesNotShowThePreviousOnesContingenciesWhileItsOwnAreComputed() {
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(
                new DefaultContingencyList("explicit", List.of(Contingency.line("X")))));
        assertEquals(1, controller.contingenciesTableView.getItems().size());
        Network other = IeeeCdfNetworkFactory.create9();

        interact(() -> {
            mainModel.addNetwork(other);
            mainModel.setNetwork(other);
            // its own computed off the FX thread: not yet
            assertTrue(controller.contingenciesTableView.getItems().isEmpty());
            assertFalse(controller.invalidCountLabel.isVisible());
        });
    }

    @Test
    void invalidExplicitContingencyIsShownButNotValid() {
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(
                new DefaultContingencyList("explicit", List.of(Contingency.line("does-not-exist")))));

        List<Contingency> shown = controller.contingenciesTableView.getItems();
        assertEquals(1, shown.size());
        assertEquals("does-not-exist", shown.getFirst().getId());
        assertTrue(ContingencyList.getValidContingencies(shown, network).isEmpty());
    }

    @Test
    void invalidContingenciesAreCountedAndCanBeShownAloneOrHidden() {
        String lineId = network.getLineStream().findFirst().orElseThrow().getId();
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(new DefaultContingencyList("explicit", List.of(
                Contingency.line(lineId),
                // invalid, although PowSyBl's Contingency.isValid only checks its last element
                Contingency.builder("partly-missing").addLine("does-not-exist").addLine(lineId).build(),
                Contingency.line("missing")))));

        Label invalidCount = lookup("#invalidCountLabel").query();
        assertTrue(invalidCount.isVisible());
        assertEquals(Messages.get("contingencies.invalid.count", 2), invalidCount.getText());

        interact(controller.showInvalidToggle::fire);
        assertEquals(List.of("partly-missing", "missing"), shownIds());
        interact(controller.showValidToggle::fire);
        // clicking the selected filter again keeps it
        interact(controller.showValidToggle::fire);
        assertTrue(controller.showValidToggle.isSelected());
        assertEquals(List.of(lineId), shownIds());

        // the filter applies to the contingencies of a refresh
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(new DefaultContingencyList("other", List.of(Contingency.line("missing-too")))));
        assertEquals(List.of(lineId), shownIds());
        assertEquals(Messages.get("contingencies.invalid.count", 3), invalidCount.getText());

        mutate(() -> mainModel.getStudy(network).getContingencyLists().clear());
        assertFalse(invalidCount.isVisible());
    }

    @Test
    void aValidContingencyKeepsTheIdAnAnalysisGivesItWhenAnInvalidOneHasItToo() {
        String lineId = network.getLineStream().findFirst().orElseThrow().getId();
        mutate(() -> {
            mainModel.getStudy(network).getContingencyLists().add(new DefaultContingencyList("first", List.of(
                    Contingency.builder("X").addLine("does-not-exist").build())));
            mainModel.getStudy(network).getContingencyLists().add(new DefaultContingencyList("second", List.of(
                    Contingency.builder("X").addLine(lineId).build())));
        });

        interact(controller.showValidToggle::fire);
        assertEquals(List.of("X"), shownIds());
        interact(controller.showInvalidToggle::fire);
        assertEquals(List.of("X (1)"), shownIds());
    }

    private List<String> shownIds() {
        return controller.contingenciesTableView.getItems().stream().map(Contingency::getId).toList();
    }

    @Test
    void columnsFitContingenciesDefinedAfterBeingShownWithValidityAtTheRightEdge() {
        // wide enough for the columns' content: narrower, the table scrolls horizontally
        interact(() -> stage.setWidth(1400));
        WaitForAsyncUtils.waitForFxEvents();
        TableView<Contingency> table = controller.contingenciesTableView;
        TableColumn<Contingency, ?> nameColumn = table.getColumns().getFirst();
        double emptyNameWidth = nameColumn.getWidth();
        // shown with no contingency, then defined: JavaFX alone would keep the columns at their empty-table widths
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(
                new DefaultContingencyList("explicit", List.of(Contingency.line("A_RATHER_LONG_CONTINGENCY_ID")))));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(nameColumn.getWidth() > emptyNameWidth + 50, () -> "name column " + nameColumn.getWidth());
        assertColumnsFillTheTable(table);

        interact(() -> stage.setWidth(stage.getWidth() + 300));
        WaitForAsyncUtils.waitForFxEvents();
        assertColumnsFillTheTable(table);
    }

    @Test
    void elementsColumnKeepsTheWidthTheUserGivesIt() {
        interact(() -> stage.setWidth(1400));
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(
                new DefaultContingencyList("explicit", List.of(Contingency.line("A_RATHER_LONG_CONTINGENCY_ID")))));
        TableView<Contingency> table = controller.contingenciesTableView;
        TableColumn<Contingency, ?> elementsColumn = table.getColumns().get(1);
        double filledWidth = elementsColumn.getWidth();

        // as the user's drag on its border
        interact(() -> table.resizeColumn(elementsColumn, 200));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(filledWidth + 200, elementsColumn.getWidth(), 1);
        interact(() -> table.resizeColumn(elementsColumn, -300));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(filledWidth - 100, elementsColumn.getWidth(), 1);

        // fitted again, it fills again
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(
                new DefaultContingencyList("other", List.of(Contingency.line("ANOTHER_ID")))));
        assertColumnsFillTheTable(table);
    }

    // the last (validity) column ends at the table's right edge, give or take its border and vertical scroll bar
    private static void assertColumnsFillTheTable(TableView<Contingency> table) {
        double columnsWidth = table.getVisibleLeafColumns().stream().mapToDouble(TableColumn::getWidth).sum();
        assertTrue(columnsWidth <= table.getWidth() && table.getWidth() - columnsWidth < 25,
                () -> "columns " + columnsWidth + " in a table of " + table.getWidth());
    }

    @Test
    void removingASubListRecomputesTheTable() {
        mutate(() -> mainModel.getStudy(network).getContingencyLists().add(
                new DefaultContingencyList("explicit", List.of(Contingency.line("does-not-exist")))));
        assertEquals(1, controller.contingenciesTableView.getItems().size());

        mutate(() -> mainModel.getStudy(network).getContingencyLists().clear());
        assertTrue(controller.contingenciesTableView.getItems().isEmpty());
    }

    @Test
    void editedCriterionListStaysSelectedAndCanBeRemoved() {
        ListView<ContingencyList> listView = lookup("#contingencyListsListView").query();
        interact(() -> {
            ContingencyList created = ContingencyListKind.LINE_CRITERION.createDefault("");
            mainModel.getStudy(network).getContingencyLists().add(created);
            listView.getSelectionModel().select(created);
        });

        SearchableCheckComboBox<Country> countries = lookup(node -> node instanceof SearchableCheckComboBox).query();
        interact(() -> countries.setChecked(List.of(Country.FR)));
        assertSame(mainModel.getStudy(network).getContingencyLists().getFirst(), listView.getSelectionModel().getSelectedItem());

        Button removeButton = lookup("#removeButton").query();
        interact(removeButton::fire);
        assertTrue(mainModel.getStudy(network).getContingencyLists().isEmpty());
    }

    @Test
    void removingAListNextToAnEditedCriterionListKeepsTheOtherIntact() {
        ListView<ContingencyList> listView = lookup("#contingencyListsListView").query();
        interact(() -> {
            mainModel.getStudy(network).getContingencyLists().add(ContingencyListKind.LINE_CRITERION.createDefault(""));
            mainModel.getStudy(network).getContingencyLists().add(ContingencyListKind.LINE_CRITERION.createDefault(""));
            listView.getSelectionModel().select(1);
        });
        SearchableCheckComboBox<Country> countries = lookup(node -> node instanceof SearchableCheckComboBox).query();
        interact(() -> countries.setChecked(List.of(Country.FR)));
        ContingencyList edited = mainModel.getStudy(network).getContingencyLists().get(1);

        // removing the first list re-selects the edited one, whose form then gets rebuilt mid-removal
        interact(() -> listView.getSelectionModel().select(0));
        Button removeButton = lookup("#removeButton").query();
        interact(removeButton::fire);

        assertEquals(List.of(edited), mainModel.getStudy(network).getContingencyLists());
        assertSame(edited, listView.getSelectionModel().getSelectedItem());
    }

    @Test
    void selectingAnotherListWithAPendingNameEditKeepsTheNewListSelected() throws TimeoutException {
        ListView<ContingencyList> listView = lookup("#contingencyListsListView").query();
        interact(() -> {
            mainModel.getStudy(network).getContingencyLists().add(ContingencyListKind.LINE_CRITERION.createDefault("first"));
            mainModel.getStudy(network).getContingencyLists().add(ContingencyListKind.LINE_CRITERION.createDefault("second"));
            listView.getSelectionModel().select(0);
        });
        TextField nameField = lookup("#nameField").query();
        // focused programmatically, its window first: a robot click doesn't focus it while another test's window
        // still has the focus, and the form commits the name on focus loss
        interact(() -> {
            Stage stage = (Stage) nameField.getScene().getWindow();
            stage.toFront();
            stage.requestFocus();
            nameField.requestFocus();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(nameField.isFocused());
        interact(() -> nameField.setText("renamed"));

        // the name field still has focus as its form is torn down for the newly selected list, and commits then
        interact(() -> listView.getSelectionModel().select(1));
        // the scene only moves focus off a removed node on its next pulse, which interact() doesn't wait for
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "renamed".equals(mainModel.getStudy(network).getContingencyLists().getFirst().getName()));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals("renamed", mainModel.getStudy(network).getContingencyLists().getFirst().getName());
        assertSame(mainModel.getStudy(network).getContingencyLists().get(1), listView.getSelectionModel().getSelectedItem());
        assertEquals("second", lookup("#nameField").<TextField>query().getText());
    }
}
