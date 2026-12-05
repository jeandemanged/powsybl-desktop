/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import javafx.scene.control.Label;
import javafx.scene.control.TableColumnBase;

/**
 * Column titles on two lines, for a table of many columns with long titles (the security analysis results): the
 * column is as narrow as its longer line. The header shows them as its graphic, alone ({@code multiline-header} in
 * {@code styles.css}), the column's text staying on one line for the table menu's column list; the fit to content
 * measures the header's label, so the graphic.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class ColumnTitles {

    // a shorter title stays on one line
    static final int MIN_LENGTH = 12;

    private ColumnTitles() {
    }

    /**
     * Shows the column's title on two lines, broken at the space closest to its middle, when it is long enough and
     * has a space.
     */
    public static void twoLines(TableColumnBase<?, ?> column) {
        String twoLines = twoLines(column.getText());
        if (twoLines != null) {
            column.setGraphic(new Label(twoLines));
            column.getStyleClass().add("multiline-header");
        }
    }

    // null when kept on one line
    static String twoLines(String title) {
        if (title == null || title.length() < MIN_LENGTH) {
            return null;
        }
        int middle = title.length() / 2;
        int split = -1;
        for (int i = 0; i < title.length(); i++) {
            if (title.charAt(i) == ' ' && (split < 0 || Math.abs(i - middle) < Math.abs(split - middle))) {
                split = i;
            }
        }
        return split < 0 ? null : title.substring(0, split) + '\n' + title.substring(split + 1);
    }
}
