/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.parameters;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.parameters.ApplicationParameters;
import com.powsybl.powsybldesktop.parameters.GuiParameters;
import com.powsybl.powsybldesktop.rao.RaoParametersSupport;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class ParametersControllerTest extends AbstractHeadlessApplicationTest {

    private ParametersController controller;
    private TabPane tabPane;
    private MainModel mainModel;
    private Button saveButton;

    @TempDir
    Path tempDir;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/parameters/parameters-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();
        tabPane = (TabPane) root.lookup("#tabPane");

        mainModel = new MainModel();
        controller.setSceneModel(new SceneModel(mainModel));
        controller.setConfigPath(tempDir.resolve("config.json"));

        // within the 1000 x 1000 headless screen (see AbstractHeadlessApplicationTest)
        Scene scene = new Scene(root, 900, 700);
        scene.getStylesheets().add(getClass().getResource("/com/powsybl/powsybldesktop/styles.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        // toolbar items are only in the scene graph once the ToolBar skin is created, on show
        saveButton = (Button) root.lookup("#saveButton");
    }

    @AfterEach
    void tearDown() {
        interact(controller::dispose);
    }

    @Test
    void hostsParametersTabsInOrder() {
        List<Tab> tabs = tabPane.getTabs();
        assertEquals(11, tabs.size());
        assertEquals("User Interface", tabs.getFirst().getText());
        assertEquals("Single Line Diagram", tabs.get(1).getText());
        assertEquals("Network Area Diagram", tabs.get(2).getText());
        assertEquals("Network Import", tabs.get(3).getText());
        assertEquals("Network Export", tabs.get(4).getText());
        assertEquals("Load Flow", tabs.get(5).getText());
        assertEquals("Security Analysis", tabs.get(6).getText());
        assertEquals("Sensitivity Analysis", tabs.get(7).getText());
        assertEquals("Remedial Action Optimization", tabs.get(8).getText());
        assertEquals("CRAC Creation", tabs.get(9).getText());
        assertEquals("CRAC Generator", tabs.get(10).getText());
        assertEquals(tabs.stream().map(Tab::getText).toList(), ParametersController.tabTitles());
    }

    @Test
    void guiTabEditsAndFollowsGuiParameters() {
        GuiParameters gui = mainModel.getParametersModel().getGuiParameters();
        ListView<?> categoryList = from(tabPane.getTabs().getFirst().getContent()).lookup(".list-view").queryListView();
        assertEquals("Decimal Places", categoryList.getItems().getFirst());
        // the first text field is the voltage decimal places
        TextField voltageField = from(tabPane.getTabs().getFirst().getContent()).lookup(".text-field").query();
        assertEquals("1", voltageField.getText());
        interact(() -> {
            voltageField.setText("3");
            voltageField.fireEvent(new ActionEvent());
        });
        assertEquals(3, gui.getDecimals(GuiParameters.Quantity.VOLTAGE));
        assertEquals(1, mainModel.getParametersModel().guiParametersRevisionProperty().get());

        interact(() -> categoryList.getSelectionModel().select(1));
        // the first check box is the first voltage range of the Map category
        CheckBox checkBox = from(tabPane.getTabs().getFirst().getContent()).lookup(".check-box").query();
        clickOn(checkBox);
        assertEquals(1, gui.getMapHiddenBaseVoltages().size());
        assertEquals(2, mainModel.getParametersModel().guiParametersRevisionProperty().get());
        assertFalse(saveButton.isDisabled());

        // as when edited from the map view
        interact(() -> {
            gui.setMapHiddenBaseVoltages(Set.of());
            mainModel.getParametersModel().guiParametersChanged();
        });
        assertTrue(checkBox.isSelected());
    }

    @Test
    void networkImportTabListsIidmFirstAndCgmes() {
        ListView<?> formatList = from(tabPane.getTabs().get(3).getContent()).lookup(".list-view").queryListView();
        assertEquals("IIDM", formatList.getItems().getFirst());
        assertTrue(formatList.getItems().contains("CGMES"));
    }

    @Test
    void networkExportTabGroupsIidmFormats() {
        ListView<?> formatList = from(tabPane.getTabs().get(4).getContent()).lookup(".list-view").queryListView();
        assertEquals("IIDM", formatList.getItems().getFirst());
        assertFalse(formatList.getItems().contains("XIIDM"));
        assertFalse(formatList.getItems().contains("BIIDM"));
        assertFalse(formatList.getItems().contains("JIIDM"));
    }

    @Test
    void editingImportParameterWritesIntoMainModel() {
        interact(() -> tabPane.getSelectionModel().select(3));
        CheckBox checkBox = from(tabPane.getTabs().get(3).getContent()).lookup(".check-box").query();
        boolean initial = checkBox.isSelected();
        clickOn(checkBox);
        assertEquals(String.valueOf(!initial), mainModel.getParametersModel().getNetworkImportParameters("IIDM").values().iterator().next());
    }

    @Test
    void editingDiagramParametersBumpsMainModelRevisions() {
        interact(() -> tabPane.getSelectionModel().select(1));
        clickOn(from(tabPane.getTabs().get(1).getContent()).lookup(".check-box").<CheckBox>query());
        assertEquals(1, mainModel.getParametersModel().sldParametersRevisionProperty().get());
        assertEquals(0, mainModel.getParametersModel().nadParametersRevisionProperty().get());

        interact(() -> tabPane.getSelectionModel().select(2));
        clickOn(from(tabPane.getTabs().get(2).getContent()).lookup(".check-box").<CheckBox>query());
        assertEquals(1, mainModel.getParametersModel().nadParametersRevisionProperty().get());
    }

    @Test
    void embeddedControllersShareMainModelParameters() {
        assertSame(mainModel.getParametersModel().loadFlowParametersProperty().get(),
                mainModel.getParametersModel().securityAnalysisParametersProperty().get().getLoadFlowParameters());
        assertSame(mainModel.getParametersModel().loadFlowParametersProperty().get(),
                mainModel.getParametersModel().sensitivityAnalysisParametersProperty().get().getLoadFlowParameters());
        assertSame(mainModel.getParametersModel().loadFlowParametersProperty().get(),
                RaoParametersSupport.sensitivityParameters(mainModel.getParametersModel().raoParametersProperty().get()).getLoadFlowParameters());
    }

    @Test
    void saveButtonIsDisabledWhileParametersMatchTheSavedFile() {
        assertFalse(saveButton.isDisabled());
        clickOn(saveButton);
        assertTrue(saveButton.isDisabled());
        assertTrue(Files.exists(tempDir.resolve("config.json")));

        interact(() -> tabPane.getSelectionModel().select(3));
        clickOn(from(tabPane.getTabs().get(3).getContent()).lookup(".check-box").<CheckBox>query());
        assertFalse(saveButton.isDisabled());
        clickOn(from(tabPane.getTabs().get(3).getContent()).lookup(".check-box").<CheckBox>query());
        assertTrue(saveButton.isDisabled());
    }

    @Test
    void importReplacesParametersAndRefreshesNetworkFormatForm() {
        Path path = tempDir.resolve("exported.json");
        interact(() -> tabPane.getSelectionModel().select(3));
        CheckBox checkBox = from(tabPane.getTabs().get(3).getContent()).lookup(".check-box").query();
        boolean initial = checkBox.isSelected();
        clickOn(checkBox);
        mainModel.getParametersModel().loadFlowParametersProperty().get().setDc(true);
        interact(() -> controller.exportTo(path));

        interact(() -> mainModel.getParametersModel().setParameters(ApplicationParameters.createDefault()));
        interact(() -> controller.importFrom(path));

        assertTrue(mainModel.getParametersModel().loadFlowParametersProperty().get().isDc());
        CheckBox refreshed = from(tabPane.getTabs().get(3).getContent()).lookup(".check-box").query();
        assertEquals(!initial, refreshed.isSelected());
    }

    @Test
    void importOfInvalidFileKeepsParametersAndNotifies() throws IOException {
        Path path = tempDir.resolve("invalid.json");
        Files.writeString(path, "[]");
        mainModel.getParametersModel().loadFlowParametersProperty().get().setDc(true);

        interact(() -> controller.importFrom(path));

        assertTrue(mainModel.getParametersModel().loadFlowParametersProperty().get().isDc());
        assertEquals(1, mainModel.getNotificationsModel().getNotifications().size());
    }
}
