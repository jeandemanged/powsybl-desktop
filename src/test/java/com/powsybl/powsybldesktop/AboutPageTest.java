/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class AboutPageTest extends AbstractHeadlessApplicationTest {

    private Parent root;

    @Override
    public void start(Stage stage) {
        SceneModel sceneModel = new SceneModel(new MainModel());
        root = Pages.load(sceneModel.routes().page(Page.ABOUT), sceneModel).view().root();
        Scene scene = new Scene(root, 900, 700);
        scene.getStylesheets().add(Objects.requireNonNull(MainApplication.class.getResource("styles.css")).toExternalForm());
        stage.setScene(scene);
        stage.show();
    }

    @Test
    void showsTheTablesInFull() {
        TabPane tabPane = from(root).lookup(".tab-pane").queryAs(TabPane.class);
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
