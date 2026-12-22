/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class MainControllerAboutTest extends AbstractHeadlessApplicationTest {

    private MainController controller;

    @Override
    public void start(Stage stage) throws IOException {
        controller = new MainController(new MainModel());
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/main-view.fxml"), Messages.bundle());
        loader.setControllerFactory(_ -> controller);
        Parent root = loader.load();
        Scene scene = new Scene(root, 900, 700);
        // the dialog inherits it, as in the application
        scene.getStylesheets().add(Objects.requireNonNull(MainApplication.class.getResource("styles.css")).toExternalForm());
        stage.setScene(scene);
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(controller::dispose);
    }

    // its showAndWait would block interact()
    private DialogPane open() {
        Platform.runLater(controller::onAbout);
        WaitForAsyncUtils.waitForFxEvents();
        return lookup(".dialog-pane").queryAs(DialogPane.class);
    }

    @Test
    void isResizable() {
        DialogPane dialogPane = open();
        interact(() -> assertTrue(((Stage) dialogPane.getScene().getWindow()).isResizable()));
    }

    @Test
    void showsTheTablesInFull() {
        DialogPane dialogPane = open();
        TabPane tabPane = from(dialogPane).lookup(".tab-pane").queryAs(TabPane.class);
        for (int tab : List.of(0, 1)) {
            interact(() -> tabPane.getSelectionModel().select(tab));
            interact(() -> {
                TableView<?> table = (TableView<?>) tabPane.getTabs().get(tab).getContent();
                List<TableCell<?, ?>> cells = from(table).lookup(".table-cell").<TableCell<?, ?>>queryAll().stream()
                        .filter(cell -> !cell.isEmpty()).toList();
                assertFalse(cells.isEmpty());
                cells.forEach(cell -> assertEquals(cell.getText(), ((Text) cell.lookup(".text")).getText()));
                assertEquals(table.getItems().size() * table.getColumns().size(), cells.size());
            });
        }
    }
}
