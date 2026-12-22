/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.navigation.NavigationType;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import javafx.stage.Stage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class PagesTest extends AbstractHeadlessApplicationTest {

    @Override
    public void start(Stage stage) {
        // pages are loaded without being shown
    }

    @ParameterizedTest
    @EnumSource(NavigationType.class)
    void everyNavigationTypeHasAPageShownWithoutNetwork(NavigationType type) {
        interact(() -> {
            Pages.LoadedPage page = Pages.load(type, SceneModel.main(new MainModel()));
            page.show(null);
            assertEquals(type, page.type());
            assertNotNull(page.root());
            page.controller().dispose();
        });
    }
}
