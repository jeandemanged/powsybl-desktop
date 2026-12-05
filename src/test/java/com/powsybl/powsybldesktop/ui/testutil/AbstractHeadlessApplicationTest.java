/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.testutil;

import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import javafx.scene.input.Clipboard;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.concurrent.TimeoutException;

/**
 * Base class for JavaFX component tests: boots the toolkit against JavaFX's built-in headless Glass
 * platform instead of a real display. The system properties must be set before the toolkit
 * initializes, so this runs in a static initializer rather than a {@code @BeforeAll}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public abstract class AbstractHeadlessApplicationTest extends ApplicationTest {

    static {
        System.setProperty("testfx.robot", "glass");
        // deliberately no testfx.headless: that flag makes TestFX reflectively install the external
        // Monocle platform, which would override the built-in one selected below
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        System.setProperty("glass.platform", "Headless");
    }

    // Every test runs under the application's default theme, as the application does (MainApplication), so that what
    // depends on styling (sizes, styles.css' theme colors) is tested as shown. Applied on the FX thread, waited for,
    // before start(Stage) builds the scene: called elsewhere, the stylesheet change would be deferred and the first
    // nodes styled without the theme's variables.
    @BeforeAll
    static void applyDefaultTheme() throws TimeoutException {
        FxToolkit.registerPrimaryStage();
        FxToolkit.setupFixture(AppTheme.DEFAULT::apply);
    }

    // The headless platform never positions a stage, and the primary stage is shared by every test class of a JVM: left
    // at NaN unless an earlier test placed it, it would make every robot click miss, depending on test order.
    // Likewise a size a test sets is explicit, kept when the next test class sets its scene: sized to the scene start(Stage)
    // just set (this runs after ApplicationTest's own @BeforeEach), the stage doesn't depend on which test ran before.
    @BeforeEach
    void positionPrimaryStage() {
        Stage stage = FxToolkit.toolkitContext().getRegisteredStage();
        interact(() -> {
            if (Double.isNaN(stage.getX()) || Double.isNaN(stage.getY())) {
                stage.setX(0);
                stage.setY(0);
            }
            stage.sizeToScene();
        });
    }

    // The headless screen is a 1000 x 1000 frame buffer that fails to draw a window with a pixel outside it, on the FX
    // thread, failing whatever test runs next. The primary stage is shared by every test class of a JVM and kept where
    // the last test left it (a position a test sets is explicit: the next show doesn't center it again), so a test may
    // move it (e.g. to center its dialogs) but the next test class showing a larger scene at that position would fail,
    // depending on test order. So every test leaves it at the origin, where any scene that fits the screen fits; the
    // first test of a JVM finds it unpositioned, and JavaFX centers it when shown.
    @AfterEach
    void resetPrimaryStagePosition() {
        Stage stage = FxToolkit.toolkitContext().getRegisteredStage();
        interact(() -> {
            stage.setX(0);
            stage.setY(0);
        });
    }

    /**
     * The clipboard's text, read on the FX thread.
     */
    protected String clipboardString() {
        String[] text = new String[1];
        interact(() -> text[0] = Clipboard.getSystemClipboard().getString());
        return text[0];
    }
}
