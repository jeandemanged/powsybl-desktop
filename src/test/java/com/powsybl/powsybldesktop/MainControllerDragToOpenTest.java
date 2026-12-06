/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.navigation.NavigationEvent;
import com.powsybl.powsybldesktop.navigation.NavigationType;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TabPane;
import javafx.scene.input.MouseButton;
import javafx.stage.Popup;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dragging a main toolbar button opens its view in a separate window.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class MainControllerDragToOpenTest extends AbstractHeadlessApplicationTest {

    private MainModel mainModel;
    private MainController controller;
    private Stage mainStage;

    @Override
    public void start(Stage stage) throws IOException {
        mainModel = new MainModel();
        controller = new MainController(mainModel);
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/powsybl/powsybldesktop/main-view.fxml"), Messages.bundle());
        loader.setControllerFactory(_ -> controller);
        Parent root = loader.load();
        Scene scene = new Scene(root, 1200, 500);
        scene.getStylesheets().add(getClass().getResource("/com/powsybl/powsybldesktop/styles.css").toExternalForm());
        stage.setScene(scene);
        stage.setX(0);
        stage.setY(0);
        stage.show();
        mainStage = stage;
    }

    @AfterEach
    void tearDown() {
        interact(controller::dispose);
    }

    private List<Stage> separateStages() {
        return listWindows().stream()
                .filter(window -> window instanceof Stage stage && stage != mainStage && stage.isShowing())
                .map(Stage.class::cast)
                .toList();
    }

    private String hintText() {
        return listWindows().stream()
                .filter(window -> window instanceof Popup popup && popup.isShowing())
                .map(window -> ((Label) ((Popup) window).getContent().getFirst()).getText())
                .findFirst()
                .orElse(null);
    }

    private NavigationType currentNavigationType() {
        NavigationEvent current = mainModel.getNavigationHistory().currentEventProperty().getValue();
        return current == null ? null : current.navigationType();
    }

    // within the main window: the headless platform doesn't deliver a drag leaving it, see SeparateWindowsTest
    @Test
    void releasedAwayFromTheButtonOpensANewWindowWithoutNavigating() {
        drag("#diagnosticsButton", MouseButton.PRIMARY).moveTo(new Point2D(600, 300));
        assertEquals(Messages.get("separateWindows.newWindow"), hintText());
        release(MouseButton.PRIMARY);

        List<Stage> stages = separateStages();
        assertEquals(1, stages.size());
        assertTrue(stages.getFirst().getTitle().endsWith(Messages.get("main.toolbar.reports")));
        assertEquals(600, stages.getFirst().getX());
        assertNull(hintText());
        assertNotEquals(NavigationType.REPORTS, currentNavigationType());
        assertFalse(lookup("#diagnosticsButton").queryAs(SplitMenuButton.class).isArmed());
    }

    // JavaFX fires a custom menu entry only on a click on its content: the shortest entry's label fills its row
    @Test
    void menuEntryIsClickableOnItsWholeRow() {
        clickOn(lookup("#inputsButton").lookup(".arrow-button").queryAs(Node.class));
        Label crac = lookup(Messages.get("main.toolbar.crac")).queryAs(Label.class);
        Label sensitivityFactors = lookup(Messages.get("main.toolbar.sensitivityFactors")).queryAs(Label.class);
        assertEquals(sensitivityFactors.getWidth(), crac.getWidth(), 0.5);

        Bounds row = crac.getParent().localToScreen(crac.getParent().getLayoutBounds());
        clickOn(new Point2D(row.getMaxX() - 3, row.getMinY() + 2));

        assertEquals(NavigationType.CRAC, currentNavigationType());
    }

    @Test
    void parametersMenuGroupsTabs() {
        List<String> entries = lookup("#parametersButton").queryAs(SplitMenuButton.class).getItems().stream()
                .map(item -> item instanceof SeparatorMenuItem ? "-" : ((Label) ((CustomMenuItem) item).getContent()).getText())
                .toList();
        assertEquals(List.of("parameters.tab.gui", "desktop.common.singleLineDiagram", "desktop.common.networkAreaDiagram", "-",
                "parameters.tab.networkImport", "parameters.tab.networkExport", "-",
                "desktop.common.loadFlow", "desktop.common.securityAnalysis", "desktop.common.sensitivityAnalysis", "desktop.common.rao", "-",
                "parameters.tab.cracCreation", "parameters.tab.cracGenerator").stream()
                .map(key -> key.equals("-") ? key : Messages.get(key)).toList(), entries);
    }

    @Test
    void parametersMenuEntryShowsItsTab() {
        clickOn(lookup("#parametersButton").lookup(".arrow-button").queryAs(Node.class));
        clickOn(Messages.get("desktop.common.loadFlow"));

        assertEquals(NavigationType.PARAMETERS, currentNavigationType());
        assertEquals(5, lookup("#tabPane").queryAs(TabPane.class).getSelectionModel().getSelectedIndex());
        assertTrue(separateStages().isEmpty());
    }

    // within the menu's popup window: the headless platform doesn't deliver a drag leaving it
    @Test
    void draggedParametersMenuEntryOpensItsTabInANewWindow() {
        clickOn(lookup("#parametersButton").lookup(".arrow-button").queryAs(Node.class));
        drag(Messages.get("desktop.common.loadFlow"), MouseButton.PRIMARY).moveTo(Messages.get("parameters.tab.gui"));
        assertEquals(Messages.get("separateWindows.newWindow"), hintText());
        release(MouseButton.PRIMARY);

        List<Stage> stages = separateStages();
        assertEquals(1, stages.size());
        assertTrue(stages.getFirst().getTitle().endsWith(Messages.get("desktop.common.parameters")));
        assertEquals(5, from(stages.getFirst().getScene().getRoot()).lookup("#tabPane").queryAs(TabPane.class).getSelectionModel().getSelectedIndex());
        assertFalse(lookup("#parametersButton").queryAs(SplitMenuButton.class).isShowing());
        assertNotEquals(NavigationType.PARAMETERS, currentNavigationType());
    }

    @Test
    void diagnosticsButtonOpensTheLastViewUsed() {
        clickOn(lookup("#diagnosticsButton").lookup(".arrow-button").queryAs(Node.class));
        clickOn(Messages.get("main.toolbar.logs"));
        assertEquals(NavigationType.LOGS, currentNavigationType());

        interact(() -> mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.PARAMETERS)));
        clickOn(Messages.get("main.toolbar.diagnostics"));
        assertEquals(NavigationType.LOGS, currentNavigationType());
    }

    // within the menu's popup window: the headless platform doesn't deliver a drag leaving it
    @Test
    void draggedDiagnosticsMenuEntryOpensItInANewWindowAndBecomesTheButtonsView() {
        clickOn(lookup("#diagnosticsButton").lookup(".arrow-button").queryAs(Node.class));
        drag(Messages.get("main.toolbar.logs"), MouseButton.PRIMARY).moveTo(Messages.get("main.toolbar.reports"));
        release(MouseButton.PRIMARY);

        List<Stage> stages = separateStages();
        assertEquals(1, stages.size());
        assertTrue(stages.getFirst().getTitle().endsWith(Messages.get("main.toolbar.logs")));
        assertFalse(lookup("#diagnosticsButton").queryAs(SplitMenuButton.class).isShowing());
        assertNotEquals(NavigationType.LOGS, currentNavigationType());
        assertEquals(Messages.get("main.toolbar.logs"), lookup("#diagnosticsButton").queryAs(SplitMenuButton.class).getTooltip().getText());
    }

    @Test
    void releasedBackOverTheButtonIsAClick() {
        drag("#diagnosticsButton", MouseButton.PRIMARY).moveBy(0, 200).moveBy(0, -200).release(MouseButton.PRIMARY);

        assertTrue(separateStages().isEmpty());
        assertEquals(NavigationType.REPORTS, currentNavigationType());
    }
}
