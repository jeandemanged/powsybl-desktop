/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.utils.OpenTarget;

/**
 * Opens pages in tabs and windows: the browser, as seen by a tab's views.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public interface Navigator {

    /**
     * Opens {@code route} from the tab of {@code source}, or from the active tab if it was closed meanwhile (e.g. from a
     * notification about a computation it started).
     */
    void open(SceneModel source, Route route, OpenTarget target);
}
