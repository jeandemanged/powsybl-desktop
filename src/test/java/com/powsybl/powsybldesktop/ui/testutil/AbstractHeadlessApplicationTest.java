/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.testutil;

import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import com.powsybl.powsybldesktop.utils.Await;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeoutException;

/**
 * Base class for JavaFX component tests: boots the toolkit against JavaFX's built-in headless Glass platform instead of
 * a real display, and gives every test a new stage of its own, the {@code stage} of {@link #start(Stage)}.
 * <p>
 * A JVM runs many test classes one after the other, with a single toolkit. Nothing a test leaves behind may reach the
 * next one, or tests fail after some test orders only (another OS, another number of cores, CI): so no test shares a
 * stage with another (TestFX's {@code ApplicationTest} gives them all the primary stage, keeping the position and size
 * the last one gave it), every window is closed after a test, and an exception escaping a thread during a test fails
 * that test, with its own stack trace (TestFX rethrows it from the next test's next robot call, with its stack trace
 * replaced by "Delayed Exception").
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public abstract class AbstractHeadlessApplicationTest extends FxRobot {

    // the system properties are read when the toolkit starts: set before any @BeforeAll
    static {
        System.setProperty("testfx.robot", "glass");
        // deliberately no testfx.headless: that flag makes TestFX reflectively install the external
        // Monocle platform, which would override the built-in one selected below
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        System.setProperty("glass.platform", "Headless");
    }

    private static final UncaughtExceptions UNCAUGHT_EXCEPTIONS = new UncaughtExceptions();

    // Starts the toolkit, once per JVM. Every test runs under the application's default theme, as the application does
    // (MainApplication), so that what depends on styling (sizes, styles.css' theme colors) is tested as shown. Applied on
    // the FX thread, waited for, before start(Stage) builds the scene: called elsewhere, the stylesheet change would be
    // deferred and the first nodes styled without the theme's variables.
    @BeforeAll
    static void startToolkit() throws TimeoutException {
        // TestFX's own time limits on starting the toolkit and on every setup step (start(Stage) included): only a hang
        // guard, as everything a test waits for (see Await)
        FxToolkit.toolkitContext().setLaunchTimeoutInMillis(Await.HANG_GUARD_SECONDS * 1000);
        FxToolkit.toolkitContext().setSetupTimeoutInMillis(Await.HANG_GUARD_SECONDS * 1000);
        FxToolkit.registerPrimaryStage();
        FxToolkit.setupFixture(AppTheme.DEFAULT::apply);
    }

    /**
     * Builds the test's scene in {@code stage}, a new stage at the screen's origin, and shows it. Called on the FX
     * thread before each test.
     */
    public abstract void start(Stage stage) throws Exception;

    // Before the subclass' @BeforeEach methods (JUnit runs a superclass' first). The stage is placed at the origin: the
    // headless platform never positions a stage (robot clicks at NaN miss), and the headless screen is a 1000 x 1000
    // frame buffer which fails to draw a window with a pixel outside it (see build-and-testing.md).
    @BeforeEach
    final void setUpStage() throws Exception {
        UNCAUGHT_EXCEPTIONS.install();
        // what an earlier test left queued on the FX thread (a runLater, a task's result) runs before this one starts
        FxToolkit.setupFixture(() -> { });
        UNCAUGHT_EXCEPTIONS.failIfAny("before the test started, from an earlier test's work still running");
        Stage stage = FxToolkit.registerStage(() -> {
            Stage created = new Stage();
            created.setX(0);
            created.setY(0);
            return created;
        });
        FxToolkit.setupFixture(() -> {
            start(stage);
            layOutShowingWindows();
            return null;
        });
    }

    /**
     * Runs {@code runnable} on the FX thread, then applies CSS and lays out every window showing, as the next pulse
     * would: what a test reads afterwards (sizes, skins, cells) doesn't depend on whether a pulse ran meanwhile, pulses
     * being scheduled by a timer thread.
     */
    @Override
    public FxRobot interact(Runnable runnable) {
        return super.interact(() -> {
            runnable.run();
            layOutShowingWindows();
        });
    }

    @Override
    public <T> FxRobot interact(Callable<T> callable) {
        return super.interact(() -> {
            T value = callable.call();
            layOutShowingWindows();
            return value;
        });
    }

    /**
     * Applies CSS and lays out every window showing, as a pulse does. FX thread.
     */
    protected static void layOutShowingWindows() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window.isShowing() && window.getScene() != null && window.getScene().getRoot() != null) {
                window.getScene().getRoot().applyCss();
                window.getScene().getRoot().layout();
            }
        }
    }

    // After the subclass' @AfterEach methods (disposing their controllers): every window is closed, the input released
    // (a button or key still pressed would be held for the next test), and the test fails if an exception escaped.
    @AfterEach
    final void tearDownStage() throws TimeoutException {
        FxToolkit.setupFixture(() -> new ArrayList<>(Window.getWindows()).forEach(Window::hide));
        release(new MouseButton[0]);
        release(new KeyCode[0]);
        UNCAUGHT_EXCEPTIONS.failIfAny("during the test");
    }

    /**
     * The clipboard's text, read on the FX thread.
     */
    protected String clipboardString() {
        String[] text = new String[1];
        interact(() -> text[0] = Clipboard.getSystemClipboard().getString());
        return text[0];
    }

    /**
     * The exceptions escaping any thread (JavaFX hands those thrown by event handlers, pulses and runLater calls to the
     * default uncaught exception handler, and carries on), recorded with their stack trace, then handed to TestFX's
     * handler, which installs itself first (WaitForAsyncUtils' static initializer).
     */
    private static final class UncaughtExceptions implements Thread.UncaughtExceptionHandler {

        private final Thread.UncaughtExceptionHandler testFxHandler;
        private final List<Throwable> recorded = new ArrayList<>();

        private UncaughtExceptions() {
            // initializes WaitForAsyncUtils, which installs its handler
            WaitForAsyncUtils.clearExceptions();
            testFxHandler = Thread.getDefaultUncaughtExceptionHandler();
        }

        @Override
        public void uncaughtException(Thread thread, Throwable exception) {
            synchronized (recorded) {
                recorded.add(exception);
            }
            if (testFxHandler != null) {
                testFxHandler.uncaughtException(thread, exception);
            }
        }

        // again before every test: the application installs its own in front of it (UnexpectedErrors), holding that
        // test's model
        void install() {
            Thread.setDefaultUncaughtExceptionHandler(this);
        }

        void failIfAny(String when) {
            List<Throwable> exceptions;
            synchronized (recorded) {
                exceptions = List.copyOf(recorded);
                recorded.clear();
            }
            // reported here, with their stack trace: not again by TestFX in a later robot call
            WaitForAsyncUtils.clearExceptions();
            if (!exceptions.isEmpty()) {
                AssertionError error = new AssertionError("Exception escaping a thread " + when + ": " + exceptions.getFirst(), exceptions.getFirst());
                exceptions.stream().skip(1).forEach(error::addSuppressed);
                throw error;
            }
        }
    }
}
