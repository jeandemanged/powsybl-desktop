/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.utils;

import org.testfx.util.WaitForAsyncUtils;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Waits in tests for what is bound to happen: background work done, a timer fired. What a test checks must not depend on
 * how fast the machine runs, so there is no time limit of a test's own: {@link #HANG_GUARD_SECONDS} only ends a test
 * that would otherwise never end (a bug: what it waits for never happens). Never wait a duration instead of a
 * condition (sleep), and never check that something hasn't happened yet once a wait returned.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class Await {

    /**
     * Far longer than anything a test waits for takes, however slow the machine.
     */
    public static final long HANG_GUARD_SECONDS = 300;

    private Await() {
    }

    /**
     * Until {@code condition} holds, evaluated on the calling thread.
     */
    public static void until(Callable<Boolean> condition) {
        try {
            WaitForAsyncUtils.waitFor(HANG_GUARD_SECONDS, TimeUnit.SECONDS, condition);
        } catch (TimeoutException e) {
            throw hung(e);
        }
    }

    /**
     * Until {@code condition} holds, evaluated on the FX thread: for state only read there (a JavaFX
     * {@link javafx.concurrent.Service}, controls).
     */
    public static void untilOnFx(Callable<Boolean> condition) {
        until(() -> WaitForAsyncUtils.asyncFx(condition).get());
    }

    /**
     * Until {@code latch} is counted down.
     */
    public static void until(CountDownLatch latch) {
        try {
            if (!latch.await(HANG_GUARD_SECONDS, TimeUnit.SECONDS)) {
                throw hung(null);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    /**
     * {@code future}'s value, once computed.
     */
    public static <T> T get(Future<T> future) throws ExecutionException {
        try {
            return future.get(HANG_GUARD_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw hung(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static AssertionError hung(Throwable cause) {
        return new AssertionError("Still not done after " + HANG_GUARD_SECONDS + " s: hung", cause);
    }
}
