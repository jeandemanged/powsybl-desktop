/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.navigation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class NavigationHistoryTest {

    private static final Route NETWORKS = Route.of("networks");
    private static final Route LOGS = Route.of("logs");
    private static final Route REPORTS = Route.of("reports");

    private final NavigationHistory history = new NavigationHistory();

    private Route shown() {
        return history.currentRouteProperty().get();
    }

    @Test
    void pastIsCappedAndFutureClearedOnNewRoute() {
        // alternate routes so no two consecutive entries are equal (see duplicateConsecutiveRouteIsNotAdded)
        for (int i = 0; i < 35; i++) {
            history.navigate(i % 2 == 0 ? NETWORKS : REPORTS);
        }
        assertEquals(30, history.getPast().size());

        history.navigateBackward();
        assertEquals(1, history.getFuture().size());

        history.navigate(LOGS);
        assertTrue(history.getFuture().isEmpty());
    }

    @Test
    void movesBackwardAndForward() {
        history.navigate(NETWORKS);
        history.navigate(LOGS);
        history.navigate(REPORTS);

        history.navigateBackward();
        assertEquals(LOGS, shown());
        history.navigateBackward();
        assertEquals(NETWORKS, shown());
        history.navigateBackward();
        assertEquals(NETWORKS, shown(), "no more past entries to go back to");

        history.navigateForward();
        assertEquals(LOGS, shown());
        history.navigateForward();
        assertEquals(REPORTS, shown());
        history.navigateForward();
        assertEquals(REPORTS, shown(), "no more future entries to go forward to");
    }

    @Test
    void duplicateConsecutiveRouteIsNotAdded() {
        history.navigate(LOGS);
        history.navigate(LOGS);

        assertEquals(List.of(LOGS), history.getPast());
    }

    @Test
    void outOfBoundsIndexIsIgnored() {
        history.navigate(NETWORKS);
        history.navigate(LOGS);

        history.navigateBackwardToIndex(-1);
        history.navigateBackwardToIndex(5);

        assertEquals(List.of(NETWORKS, LOGS), history.getPast());
        assertTrue(history.getFuture().isEmpty());
    }

    // a row selected: Back must return to it, without one more entry
    @Test
    void replacingTheCurrentEntryNeitherAddsNorNavigates() {
        history.navigate(NETWORKS);
        history.navigate(LOGS);

        history.replaceCurrent(REPORTS);

        assertEquals(List.of(NETWORKS, REPORTS), history.getPast());
        assertEquals(LOGS, shown());
    }

    @Test
    void forgettingTheCurrentEntryGoesToThePreviousOneElseHome() {
        history.navigate(NETWORKS);
        history.navigate(LOGS);

        history.update(route -> route.equals(LOGS) ? null : route, () -> REPORTS);
        assertEquals(List.of(NETWORKS), history.getPast());
        assertEquals(NETWORKS, shown());

        history.update(_ -> null, () -> REPORTS);
        assertEquals(List.of(REPORTS), history.getPast());
        assertEquals(REPORTS, shown());
    }

    @Test
    void entriesMadeEqualAreMerged() {
        history.navigate(NETWORKS);
        history.navigate(LOGS);
        history.navigate(REPORTS);

        history.update(route -> route.equals(LOGS) ? NETWORKS : route, () -> LOGS);

        assertEquals(List.of(NETWORKS, REPORTS), history.getPast());
    }
}
