/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Orientation;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.SkinBase;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableColumnBase;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.NestedTableColumnHeader;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.control.skin.TableHeaderRow;
import javafx.scene.control.skin.TableViewSkin;
import javafx.scene.control.skin.VirtualFlow;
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
 *   <li>{@link #fitToContent} fits the columns again, as when first shown, for a table whose rows changed since: JavaFX
 *   fits a column only once, and not at all when the table has no rows then. Only its first {@link #FIT_ROWS} rows are
 *   measured, as JavaFX does. A table not laid out yet (no skin, e.g.
 *   in a tab never shown) is fitted when first laid out.</li>
 *   <li>A column is made wide enough for its title when first laid out, its title never truncated then: JavaFX
 *   fits only a column at its default width, and not at all when the table has no rows.</li>
 *   <li>A column marked by {@link #fill} takes the width the other columns leave, never less than its fit to its
 *   content: the columns after it end at the table's right edge. Once the user resizes it, it keeps their width
 *   until fitted again ({@link #fitToContent}, or the double-click on its border).</li>
 * </ul>
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class TableAutoFitLimiter {

    private static final int MAX_SCANNED_ROWS = 1000;
    // of a fit of every column, JavaFX's own number when first shown: a cell is styled for each row and column on the FX
    // thread, which 1000 rows of a dozen columns would freeze
    private static final int FIT_ROWS = 30;
    private static final double MAX_WINDOW_WIDTH_SHARE = 0.3;
    private static final double FIT_PADDING = 10;
    private static final String FIT_SAMPLE_KEY = TableAutoFitLimiter.class.getName() + ".fitSample";
    private static final String FILL_KEY = TableAutoFitLimiter.class.getName() + ".fill";
    private static final String FITTED_WIDTH_KEY = TableAutoFitLimiter.class.getName() + ".fittedWidth";
    // the width fill() last gave the column: another one it has, not set by a fit, is the user's
    private static final String FILLED_WIDTH_KEY = TableAutoFitLimiter.class.getName() + ".filledWidth";
    private static final String USER_SIZED_KEY = TableAutoFitLimiter.class.getName() + ".userSized";
    private static final String FIT_PENDING_KEY = TableAutoFitLimiter.class.getName() + ".fitPending";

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
     * Makes the column take the width the table's other columns leave, at least its fit to its content. For a table
     * with the default (unconstrained) resize policy.
     */
    public static void fill(TableColumnBase<?, ?> column) {
        column.getProperties().put(FILL_KEY, Boolean.TRUE);
    }

    /**
     * Fits the resizable columns of {@code tableView} to its rows, as when first shown: now, or when first laid out if
     * it wasn't yet (no skin yet, e.g. in a tab never shown); nothing when it has no rows then.
     */
    public static void fitToContent(TableView<?> tableView) {
        if (tableView.getSkin() instanceof LimitedTableViewSkin<?> skin && skin.laidOut) {
            skin.fitToContent();
        } else {
            tableView.getProperties().put(FIT_PENDING_KEY, Boolean.TRUE);
        }
    }

    /**
     * Public, with a public constructor, for {@code styles.css}'s {@code -fx-skin}.
     */
    public static final class LimitedTableViewSkin<S> extends TableViewSkin<S> {

        // held: a flatMap binding is only observed through a strong reference
        private final ObservableValue<Number> windowWidth;
        // fitted to their content before the window had a width
        private final Set<TableColumnBase<?, ?>> uncappedFits = new HashSet<>();
        // a column's width change alone doesn't lay the table out again, which fill() needs; removed on dispose
        private final InvalidationListener columnWidthListener = _ -> {
            TableView<S> table = getSkinnable();
            if (table != null && table.getVisibleLeafColumns().stream().anyMatch(column -> column.getProperties().containsKey(FILL_KEY))) {
                table.requestLayout();
            }
        };
        private boolean laidOut;

        public LimitedTableViewSkin(TableView<S> tableView) {
            super(tableView);
            windowWidth = tableView.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::widthProperty);
            tableView.getVisibleLeafColumns().forEach(column -> column.widthProperty().addListener(columnWidthListener));
            registerListChangeListener(tableView.getVisibleLeafColumns(), change -> {
                while (change.next()) {
                    change.getRemoved().forEach(column -> ((TableColumnBase<?, ?>) column).widthProperty().removeListener(columnWidthListener));
                    change.getAddedSubList().forEach(column -> ((TableColumnBase<?, ?>) column).widthProperty().addListener(columnWidthListener));
                }
            });
            registerChangeListener(windowWidth, _ -> {
                if (hasWindowWidth()) {
                    uncappedFits.forEach(this::capFit);
                    uncappedFits.clear();
                }
            });
        }

        @Override
        public void dispose() {
            TableView<S> table = getSkinnable();
            if (table != null) {
                table.getVisibleLeafColumns().forEach(column -> column.widthProperty().removeListener(columnWidthListener));
            }
            super.dispose();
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
                setFittedPrefWidth(column, cap);
                column.getProperties().computeIfPresent(FITTED_WIDTH_KEY, (_, _) -> column.getWidth());
            }
        }

        void fitToContent() {
            if (getSkinnable().getItems() == null || getSkinnable().getItems().isEmpty()) {
                return;
            }
            for (TableColumnBase<?, ?> column : getSkinnable().getVisibleLeafColumns()) {
                if (column.isResizable() && header(getTableHeaderRow().getRootHeader(), column) instanceof LimitedTableColumnHeader header) {
                    header.resizeColumnToFitContent(FIT_ROWS);
                }
            }
        }

        private static TableColumnHeader header(NestedTableColumnHeader parent, TableColumnBase<?, ?> column) {
            for (TableColumnHeader header : parent.getColumnHeaders()) {
                if (header.getTableColumn() == column) {
                    return header;
                }
                if (header instanceof NestedTableColumnHeader nested && header(nested, column) instanceof TableColumnHeader found) {
                    return found;
                }
            }
            return null;
        }

        // after the flow's layout, which shows or hides its vertical scroll bar: a width changed here lays the table
        // out again, in which it no longer changes
        @Override
        protected void layoutChildren(double x, double y, double w, double h) {
            super.layoutChildren(x, y, w, h);
            laidOut = true;
            if (getSkinnable().getProperties().remove(FIT_PENDING_KEY) != null) {
                fitToContent();
            }
            if (getSkinnable().getColumnResizePolicy() == TableView.UNCONSTRAINED_RESIZE_POLICY) {
                getSkinnable().getVisibleLeafColumns().stream()
                        .filter(column -> column.getProperties().containsKey(FILL_KEY))
                        .findFirst()
                        .ifPresent(this::fill);
            }
        }

        private void fill(TableColumnBase<?, ?> column) {
            VirtualFlow<?> flow = getVirtualFlow();
            if (column.getProperties().get(FILLED_WIDTH_KEY) instanceof Double filled && Math.abs(column.getWidth() - filled) >= 1) {
                // resized by the user (their drag on its border, which JavaFX applies with no hook)
                column.getProperties().remove(FILLED_WIDTH_KEY);
                column.getProperties().put(USER_SIZED_KEY, Boolean.TRUE);
            }
            if (flow.getWidth() <= 0 || column.getProperties().containsKey(USER_SIZED_KEY)) {
                return;
            }
            double contentWidth = flow.getWidth() - flow.getChildrenUnmodifiable().stream()
                    .mapToDouble(node -> node instanceof ScrollBar bar && bar.getOrientation() == Orientation.VERTICAL && bar.isVisible() ? bar.getWidth() : 0)
                    .sum();
            double others = getSkinnable().getVisibleLeafColumns().stream()
                    .filter(other -> other != column)
                    .mapToDouble(TableColumnBase::getWidth)
                    .sum();
            double fitted = column.getProperties().get(FITTED_WIDTH_KEY) instanceof Double width ? width : column.getMinWidth();
            double width = Math.floor(Math.max(fitted, contentWidth - others));
            if (Math.abs(column.getWidth() - width) >= 1) {
                column.setPrefWidth(width);
            }
            // as set: bounded by the column's min and max widths
            column.getProperties().put(FILLED_WIDTH_KEY, column.getWidth());
        }

        @Override
        protected TableHeaderRow createTableHeaderRow() {
            return new LimitedTableHeaderRow(this);
        }
    }

    // a width set by a fit, not the user's: a fill column fills again from it
    private static void setFittedPrefWidth(TableColumnBase<?, ?> column, double width) {
        column.setPrefWidth(width);
        column.getProperties().remove(FILLED_WIDTH_KEY);
        column.getProperties().remove(USER_SIZED_KEY);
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

    // a row with a single cell
    private static final class MeasureRowSkin extends SkinBase<TableRow<?>> {
        MeasureRowSkin(TableRow<?> row, TableCell<?, ?> cell) {
            super(row);
            getChildren().add(cell);
        }
    }

    private static final class LimitedTableColumnHeader extends TableColumnHeader {
        // whether its title was checked to fit, once: the user may narrow it afterwards
        private boolean titleChecked;

        LimitedTableColumnHeader(TableColumnBase<?, ?> tc) {
            super(tc);
        }

        // JavaFX fits only a column left at its default width, and only when the table has rows: a column given a
        // width (a column of ids...) or a table empty when shown would otherwise truncate a longer title
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            TableColumnBase<?, ?> column = getTableColumn();
            if (titleChecked || column == null || getWidth() <= 0 || !(lookup(".label") instanceof Label label)) {
                return;
            }
            titleChecked = true;
            if (!column.isResizable() || !(getTableSkin() instanceof LimitedTableViewSkin<?> skin)
                    || skin.getSkinnable().getColumnResizePolicy() != TableView.UNCONSTRAINED_RESIZE_POLICY) {
                return;
            }
            double titleWidth = Math.ceil(snappedLeftInset() + label.prefWidth(-1) + snappedRightInset());
            if (column.getWidth() < titleWidth) {
                setFittedPrefWidth(column, titleWidth);
            }
        }

        // maxRows <= 0 is the double-click gesture's "scan every row" request, any other the fit when first shown -
        // see class doc.
        @Override
        protected void resizeColumnToFitContent(int maxRows) {
            int rows = maxRows <= 0 ? MAX_SCANNED_ROWS : maxRows;
            if (!(getTableSkin() instanceof LimitedTableViewSkin<?> skin)) {
                super.resizeColumnToFitContent(rows);
                return;
            }
            if (maxRows > 0 && skin.getSkinnable().getProperties().containsKey(FIT_PENDING_KEY)) {
                // JavaFX's own when first shown: every column is about to be fitted
                return;
            }
            if (skin.getSkinnable().getColumnResizePolicy() == TableView.UNCONSTRAINED_RESIZE_POLICY && getTableColumn() instanceof TableColumn<?, ?> column) {
                fitToCells(skin, column, rows);
            } else {
                super.resizeColumnToFitContent(rows);
                // JavaFX sets the width alone: a pref width set later (fill) to its value from before would not apply
                setFittedPrefWidth(getTableColumn(), getTableColumn().getWidth());
            }
            if (maxRows > 0) {
                if (getTableColumn().getProperties().get(FIT_SAMPLE_KEY) instanceof String sample) {
                    fitSample(skin, sample);
                }
                skin.fitted(getTableColumn());
            }
            if (skin.getSkinnable().getItems() != null && !skin.getSkinnable().getItems().isEmpty()) {
                // what fill() keeps at least: the double-click gesture's fit too
                getTableColumn().getProperties().put(FITTED_WIDTH_KEY, getTableColumn().getWidth());
            }
        }

        // As JavaFX (TableColumnHeader, JavaFX 27), but for the row the measured cell is in: JavaFX's has the cells of all
        // the columns, updated and styled again for each row and column measured
        @SuppressWarnings("unchecked")
        private <S, T> void fitToCells(LimitedTableViewSkin<S> skin, TableColumn<?, T> tableColumn, int maxRows) {
            TableView<S> table = skin.getSkinnable();
            TableColumn<S, T> column = (TableColumn<S, T>) tableColumn;
            if (!column.isResizable() || table.getItems() == null || table.getItems().isEmpty()) {
                return;
            }
            TableCell<S, T> cell = column.getCellFactory().call(column);
            // its own preferred width, not its column's
            cell.getProperties().put("deferToParentPrefWidth", Boolean.TRUE);
            TableRow<S> row = new TableRow<>();
            row.setSkin(new MeasureRowSkin(row, cell));
            row.updateTableView(table);
            skin.getChildren().add(row);
            cell.updateTableColumn(column);
            cell.updateTableView(table);
            double width = 0;
            for (int i = 0; i < Math.min(maxRows, table.getItems().size()); i++) {
                row.updateIndex(i);
                cell.updateTableRow(row);
                cell.updateIndex(i);
                if (cell.getGraphic() != null || cell.getText() != null && !cell.getText().isEmpty()) {
                    row.applyCss();
                    width = Math.max(width, cell.prefWidth(-1));
                }
            }
            skin.getChildren().remove(row);
            // their listeners released
            row.updateIndex(-1);
            cell.updateIndex(-1);
            applyCss();
            double title = lookup(".label") instanceof Label label ? snappedLeftInset() + label.prefWidth(-1) + snappedRightInset() + FIT_PADDING : 0;
            setFittedPrefWidth(column, Math.max(width, title) + FIT_PADDING);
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
                setFittedPrefWidth(column, width);
            }
        }
    }
}
