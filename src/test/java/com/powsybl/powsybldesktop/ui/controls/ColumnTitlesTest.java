/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class ColumnTitlesTest {

    @Test
    void longTitlesBreakAtTheSpaceClosestToTheirMiddle() {
        assertEquals("Worst Flow\nViolation", ColumnTitles.twoLines("Worst Flow Violation"));
        assertEquals("Distributed\nActive Power (MW)", ColumnTitles.twoLines("Distributed Active Power (MW)"));
        assertNull(ColumnTitles.twoLines("Contingency"));
        assertNull(ColumnTitles.twoLines("Islanding"));
        assertNull(ColumnTitles.twoLines("Acceptable_Duration"));
    }
}
