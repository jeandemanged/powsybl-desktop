/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.Scene;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class TableAutoFitLimiterTest extends AbstractHeadlessApplicationTest {

    private static final String LONG_ID = "VERY_LONG_IDENTIFIER_".repeat(20);

    private Stage stage;
    private TableView<String> unconstrained;
    private TableView<String> constrained;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        unconstrained = table();
        constrained = table();
        constrained.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Scene scene = new Scene(new VBox(unconstrained, constrained), 800, 600);
        // the stylesheet alone sets the skin, as for most of the application's tables
        scene.getStylesheets().add(Objects.requireNonNull(TableAutoFitLimiterTest.class.getResource("/com/powsybl/powsybldesktop/styles.css")).toExternalForm());
        stage.setScene(scene);
        stage.show();
    }

    private static TableView<String> table() {
        TableView<String> table = new TableView<>();
        TableColumn<String, String> id = new TableColumn<>("Id");
        id.setCellValueFactory(features -> new ReadOnlyStringWrapper(features.getValue()));
        TableColumn<String, String> name = new TableColumn<>("Name");
        name.setCellValueFactory(features -> new ReadOnlyStringWrapper("name"));
        // as a load flow result column, empty while NaN
        TableColumn<String, String> empty = new TableColumn<>("P");
        empty.setCellValueFactory(features -> new ReadOnlyStringWrapper(""));
        empty.getStyleClass().add("right-aligned-column");
        TableAutoFitLimiter.fitAtLeast(empty, "-000.0");
        TableColumn<String, String> computed = new TableColumn<>("P");
        computed.setCellValueFactory(features -> new ReadOnlyStringWrapper("-123.4"));
        computed.getStyleClass().add("right-aligned-column");
        table.getColumns().setAll(List.of(id, name, empty, computed));
        table.getItems().setAll(LONG_ID, "short");
        return table;
    }

    private TableColumn<String, ?> idColumn(TableView<String> table) {
        WaitForAsyncUtils.waitForFxEvents();
        return table.getColumns().getFirst();
    }

    @Test
    void columnFittedToLongContentWhenFirstShownIsCappedAtThirtyPercentOfTheWindow() {
        assertInstanceOf(TableAutoFitLimiter.LimitedTableViewSkin.class, unconstrained.getSkin());
        assertEquals(240, idColumn(unconstrained).getWidth(), 0.5);
    }

    @Test
    void columnGivenASampleIsFirstFittedToHoldIt() {
        TableColumn<String, ?> empty = unconstrained.getColumns().get(2);
        TableColumn<String, ?> computed = unconstrained.getColumns().get(3);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(computed.getWidth() > unconstrained.getColumns().get(1).getWidth() - 10, "header alone would be narrower");
        assertEquals(computed.getWidth(), empty.getWidth(), 0.5);
    }

    @Test
    void columnCanBeWidenedByHandBeyondTheCap() {
        interact(() -> unconstrained.resizeColumn(idColumn(unconstrained), 300));
        assertEquals(540, idColumn(unconstrained).getWidth(), 0.5);
    }

    @Test
    void capAppliesOnlyToTheFirstFit() {
        interact(() -> stage.setWidth(500));
        assertEquals(240, idColumn(unconstrained).getWidth(), 0.5);
    }

    @Test
    void fittingALargeTableOnlyMeasuresItsFirstRows() {
        interact(() -> unconstrained.getItems().setAll(IntStream.range(0, 5000).mapToObj(String::valueOf).toList()));
        Set<String> measured = new HashSet<>();
        TableColumn<String, String> id = new TableColumn<>("Id");
        id.setCellValueFactory(features -> {
            measured.add(features.getValue());
            return new ReadOnlyStringWrapper(features.getValue());
        });
        interact(() -> unconstrained.getColumns().setAll(List.of(id)));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> TableAutoFitLimiter.fitToContent(unconstrained));
        // each measured by a cell built on the FX thread
        assertTrue(measured.size() < 100, () -> measured.size() + " rows");
    }

    @Test
    void fittingAColumnOnlyBuildsItsOwnCells() {
        AtomicInteger updates = new AtomicInteger();
        List<TableColumn<String, String>> columns = IntStream.range(0, 12).mapToObj(i -> {
            TableColumn<String, String> column = new TableColumn<>("Column " + i);
            column.setCellValueFactory(features -> new ReadOnlyStringWrapper(features.getValue()));
            column.setCellFactory(_ -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(item);
                    updates.incrementAndGet();
                }
            });
            return column;
        }).toList();
        interact(() -> unconstrained.getItems().setAll(IntStream.range(0, 100).mapToObj(String::valueOf).toList()));
        interact(() -> unconstrained.getColumns().setAll(columns));
        WaitForAsyncUtils.waitForFxEvents();
        updates.set(0);
        interact(() -> TableAutoFitLimiter.fitToContent(unconstrained));
        // 30 rows of 12 columns, and what the change of width redraws: 12 times more with the cells of whole rows
        assertTrue(updates.get() < 1000, () -> updates.get() + " cells");
    }

    @Test
    void tableFittedBeforeItsFirstLayoutIsFittedThen() {
        TableView<String> hidden = new TableView<>();
        TableColumn<String, String> id = new TableColumn<>("Id");
        id.setCellValueFactory(features -> new ReadOnlyStringWrapper(features.getValue()));
        // as a column given a width for no rows
        id.setPrefWidth(300);
        hidden.getColumns().add(id);
        hidden.getItems().add("short");
        // no skin yet, as a table in a tab never shown
        interact(() -> TableAutoFitLimiter.fitToContent(hidden));
        interact(() -> ((VBox) stage.getScene().getRoot()).getChildren().add(hidden));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(id.getWidth() < 150, () -> "id column " + id.getWidth());
    }

    @Test
    void constrainedTableIsLeftAlone() {
        assertTrue(constrained.getColumns().stream().mapToDouble(TableColumn::getWidth).sum() > 700);
    }
}
