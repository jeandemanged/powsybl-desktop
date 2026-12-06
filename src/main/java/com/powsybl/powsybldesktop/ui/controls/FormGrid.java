/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * A two-column form: labels on the left, never truncated, controls on the right, filling the width left; each row's
 * label and control on a common text baseline, its fields compact ({@code form-grid} in {@code styles.css}). Rows are
 * added below the last one.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class FormGrid {

    private static final double HGAP = 8;
    private static final double VGAP = 6;

    private FormGrid() {
    }

    public static GridPane create() {
        GridPane grid = new GridPane();
        configure(grid);
        return grid;
    }

    /**
     * Sets up a grid declared elsewhere (in FXML) as {@link #create} does.
     */
    public static void configure(GridPane grid) {
        grid.getStyleClass().add("form-grid");
        grid.setHgap(HGAP);
        grid.setVgap(VGAP);
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(Region.USE_PREF_SIZE);
        labels.setHalignment(HPos.LEFT);
        ColumnConstraints controls = new ColumnConstraints();
        controls.setHgrow(Priority.ALWAYS);
        controls.setFillWidth(true);
        grid.getColumnConstraints().setAll(labels, controls);
    }

    /**
     * Adds a row; {@code control} stretched to the column's width when {@code fill}, at its preferred width otherwise.
     */
    public static void addRow(GridPane grid, Label label, Node control, boolean fill) {
        int row = grid.getRowCount();
        GridPane.setValignment(label, VPos.BASELINE);
        GridPane.setValignment(control, VPos.BASELINE);
        if (fill && control instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        grid.addRow(row, label, control);
    }

    public static void addRow(GridPane grid, Label label, Node control) {
        addRow(grid, label, control, true);
    }
}
