/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.utils;

/**
 * Where a link opens its page, as in a web browser.
 *
 * @param screenX of a {@link Kind#DROP}, on the screen
 * @param screenY of a {@link Kind#DROP}, on the screen
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public record OpenTarget(Kind kind, double screenX, double screenY) {

    public enum Kind {
        /** The tab holding the link. */
        CURRENT_TAB,
        /** A new tab next to it, not selected. */
        BACKGROUND_TAB,
        NEW_WINDOW,
        /** Where the link was dropped: a new tab of the window there, or a new window. */
        DROP
    }

    public static final OpenTarget CURRENT_TAB = new OpenTarget(Kind.CURRENT_TAB, 0, 0);
    public static final OpenTarget BACKGROUND_TAB = new OpenTarget(Kind.BACKGROUND_TAB, 0, 0);
    public static final OpenTarget NEW_WINDOW = new OpenTarget(Kind.NEW_WINDOW, 0, 0);

    public static OpenTarget dropAt(double screenX, double screenY) {
        return new OpenTarget(Kind.DROP, screenX, screenY);
    }
}
