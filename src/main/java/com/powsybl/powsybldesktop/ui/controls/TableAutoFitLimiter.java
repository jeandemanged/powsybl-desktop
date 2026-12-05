/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import javafx.beans.value.ObservableValue;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumnBase;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.NestedTableColumnHeader;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.control.skin.TableHeaderRow;
import javafx.scene.control.skin.TableViewSkin;
import javafx.stage.Window;

import java.util.HashSet;
import java.util.Set;

/**
 * The skin of every table of the application, set by {@code styles.css} ({@code -fx-skin}) and by {@link #install}
 * for a table shown before, or without, the stylesheet.
 * <ul>
 *   <li>Double-clicking a column header's resize border makes JavaFX's default {@code TableColumnHeader} call
 *   {@code resizeColumnToFitContent(-1)}, which measures every row in the table on the FX thread - for a table
 *   with several thousand rows (a large network's Generators/Lines/Buses/... table, or the Logs table) that
 *   stalls or crashes the UI. Its column headers cap that scan at {@link #MAX_SCANNED_ROWS} rows instead, which
 *   every {@code protected}/overridable creation method involved ({@code TableViewSkin.createTableHeaderRow},
 *   {@code TableHeaderRow.createRootHeader}, {@code NestedTableColumnHeader.createTableColumnHeader},
 *   {@code TableColumnHeader.resizeColumnToFitContent}) is designed for.</li>
 *   <li>The automatic fit of a column to its content when first shown ({@code resizeColumnToFitContent(30)}, a
 *   column at its default width) makes it at most {@link #MAX_WINDOW_WIDTH_SHARE} of its window's width: a network's
 *   very long ids or names. JavaFX fits it as its header joins a scene, often before the window has a width: the
 *   column is then narrowed once the window has one. The user can still widen it beyond, by hand or by that
 *   double-click. A table with a constrained resize policy is left alone, its columns sharing the table's own
 *   width.</li>
 *   <li>That fit also makes a column given a sample text ({@link #fitAtLeast}) wide enough for it: a load flow
 *   result column otherwise fits its header alone while its values are NaN (shown empty), and shows "..." once
 *   computed.</li>
 * </ul>
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class TableAutoFitLimiter {

    private static final int MAX_SCANNED_ROWS = 1000;
    private static final double MAX_WINDOW_WIDTH_SHARE = 0.3;
    private static final double FIT_PADDING = 10;
    private static final String FIT_SAMPLE_KEY = TableAutoFitLimiter.class.getName() + ".fitSample";

    private TableAutoFitLimiter() {
    }

    public static <S> void install(TableView<S> tableView) {
        tableView.setSkin(new LimitedTableViewSkin<>(tableView));
    }

    /**
     * Makes the column's fit to its content when first shown at least as wide as a cell showing {@code sample}.
     */
    public static void fitAtLeast(TableColumnBase<?, ?> column, String sample) {
        column.getProperties().put(FIT_SAMPLE_KEY, sample);
    }

    /**
     * Public, with a public constructor, for {@code styles.css}'s {@code -fx-skin}.
     */
    public static final class LimitedTableViewSkin<S> extends TableViewSkin<S> {

        // held: a flatMap binding is only observed through a strong reference
        private final ObservableValue<Number> windowWidth;
        // fitted to their content before the window had a width
        private final Set<TableColumnBase<?, ?>> uncappedFits = new HashSet<>();

        public LimitedTableViewSkin(TableView<S> tableView) {
            super(tableView);
            windowWidth = tableView.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::widthProperty);
            registerChangeListener(windowWidth, _ -> {
                if (hasWindowWidth()) {
                    uncappedFits.forEach(this::capFit);
                    uncappedFits.clear();
                }
            });
        }

        private boolean hasWindowWidth() {
            Number width = windowWidth.getValue();
            return width != null && width.doubleValue() > 0;
        }

        private void fitted(TableColumnBase<?, ?> column) {
            if (hasWindowWidth()) {
                capFit(column);
            } else {
                uncappedFits.add(column);
            }
        }

        private void capFit(TableColumnBase<?, ?> column) {
            double cap = windowWidth.getValue().doubleValue() * MAX_WINDOW_WIDTH_SHARE;
            if (getSkinnable().getColumnResizePolicy() == TableView.UNCONSTRAINED_RESIZE_POLICY && column.getWidth() > cap) {
                // sets the width too (TableColumnBase), bounded by the min width
                column.setPrefWidth(cap);
            }
        }

        @Override
        protected TableHeaderRow createTableHeaderRow() {
            return new LimitedTableHeaderRow(this);
        }
    }

    private static final class LimitedTableHeaderRow extends TableHeaderRow {
        LimitedTableHeaderRow(TableViewSkin<?> skin) {
            super(skin);
        }

        @Override
        protected NestedTableColumnHeader createRootHeader() {
            return new LimitedNestedTableColumnHeader(null);
        }
    }

    private static final class LimitedNestedTableColumnHeader extends NestedTableColumnHeader {
        LimitedNestedTableColumnHeader(TableColumnBase<?, ?> tc) {
            super(tc);
        }

        // Mirrors NestedTableColumnHeader's own default: null col is the header's title-label placeholder,
        // and col == getTableColumn() is a nested header's own label recursing on itself - both need the
        // plain leaf header, not another nesting level, or construction stack-overflows/NPEs.
        @Override
        @SuppressWarnings("unchecked")
        protected TableColumnHeader createTableColumnHeader(TableColumnBase col) {
            return col == null || col.getColumns().isEmpty() || col == getTableColumn()
                    ? new LimitedTableColumnHeader(col) : new LimitedNestedTableColumnHeader(col);
        }
    }

    private static final class LimitedTableColumnHeader extends TableColumnHeader {
        LimitedTableColumnHeader(TableColumnBase<?, ?> tc) {
            super(tc);
        }

        // maxRows <= 0 is the double-click gesture's "scan every row" request, any other the fit when first shown -
        // see class doc.
        @Override
        protected void resizeColumnToFitContent(int maxRows) {
            super.resizeColumnToFitContent(maxRows <= 0 ? MAX_SCANNED_ROWS : maxRows);
            if (maxRows > 0 && getTableSkin() instanceof LimitedTableViewSkin<?> skin) {
                if (getTableColumn().getProperties().get(FIT_SAMPLE_KEY) instanceof String sample) {
                    fitSample(skin, sample);
                }
                skin.fitted(getTableColumn());
            }
        }

        // measured as JavaFX measures a cell for the fit (TableColumnHeader, JavaFX 27): styled by the table's
        // stylesheets (styles.css' table cell font, the theme's cell padding, set on a row's cells) and the column's
        // style classes, plus the 10 pixels it adds (reading the padding of a cell with no skin yet)
        private void fitSample(LimitedTableViewSkin<?> skin, String sample) {
            TableColumnBase<?, ?> column = getTableColumn();
            if (!column.isResizable()) {
                return;
            }
            Label cell = new Label(sample);
            cell.getStyleClass().add("table-cell");
            cell.getStyleClass().addAll(column.getStyleClass());
            Group row = new Group(cell);
            row.getStyleClass().add("table-row-cell");
            skin.getChildren().add(row);
            row.applyCss();
            double width = cell.prefWidth(-1) + FIT_PADDING;
            skin.getChildren().remove(row);
            if (column.getWidth() < width) {
                column.setPrefWidth(width);
            }
        }
    }
}
