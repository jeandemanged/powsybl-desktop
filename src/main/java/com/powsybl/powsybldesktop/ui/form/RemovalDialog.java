/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.form;

import com.powsybl.iidm.network.Identifiable;
import com.powsybl.powsybldesktop.core.NetworkChanges;
import com.powsybl.powsybldesktop.network.edit.Kinds;
import com.powsybl.powsybldesktop.network.edit.Removals;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import com.powsybl.powsybldesktop.utils.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Removes a network object through {@link Removals} after a confirmation listing what goes with it.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class RemovalDialog {

    private static final int MAX_LISTED = 15;

    private RemovalDialog() {
    }

    /**
     * Asks for confirmation, then removes {@code identifiable}; a failure is reported as an error notification.
     */
    public static void confirmThenRemove(SceneModel sceneModel, Identifiable<?> identifiable) {
        TabDialog.confirm(sceneModel, Messages.get("edit.remove.confirm", Kinds.describe(identifiable)), details(Removals.dependents(identifiable)),
                () -> NetworkChanges.remove(sceneModel.getMainModel(), identifiable));
    }

    private static String details(List<String> dependents) {
        if (dependents.isEmpty()) {
            return null;
        }
        List<String> listed = dependents.stream().limit(MAX_LISTED).map(dependent -> "- " + dependent).collect(Collectors.toCollection(ArrayList::new));
        if (dependents.size() > MAX_LISTED) {
            listed.add(Messages.get("edit.remove.more", dependents.size() - MAX_LISTED));
        }
        return Messages.get("edit.remove.alsoRemoved") + "\n" + String.join("\n", listed);
    }
}
