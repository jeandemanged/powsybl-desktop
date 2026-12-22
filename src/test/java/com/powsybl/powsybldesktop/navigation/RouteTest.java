/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.navigation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class RouteTest {

    @Test
    void printsPathAndSortedParameters() {
        Route route = Route.of("ieee14", "tables", "generators").with("tab", "2").with("selected", "GEN1");
        assertEquals("/ieee14/tables/generators?selected=GEN1&tab=2", route.toString());
    }

    // equipment ids are free text
    @ParameterizedTest
    @ValueSource(strings = {"a/b", "a b+c", "50%", "x?y=z&t", "é~#", "", ".."})
    void anyIdSurvivesPrintingAndParsing(String id) {
        Route route = Route.of("ieee14", "equipment", id).with("selected", id);
        assertEquals(route, Route.parse(route.toString()));
    }

    @Test
    void parametersDontChangeThePage() {
        Route route = Route.of("ieee14", "tables", "loads");
        Route selected = route.with("selected", "L1");
        assertNotEquals(route, selected);
        assertTrue(route.samePath(selected));
        assertEquals(route, selected.with("selected", null));
        assertNull(route.param("selected"));
    }

    @Test
    void refusesWhatIsNotARoute() {
        assertThrows(IllegalArgumentException.class, () -> Route.parse("ieee14"));
        assertThrows(IllegalArgumentException.class, () -> Route.parse("/ieee14?selected"));
    }
}
