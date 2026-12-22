/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.ui.DisposableController;
import javafx.scene.Parent;

/**
 * A view and its controller, to dispose once it is no longer shown.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public record LoadedView(Parent root, DisposableController controller) {
}
