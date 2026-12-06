/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.utils.Await;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The computations run when the test runs them, on its thread, and the requests pause when the test says so: nothing
 * checked depends on how fast the machine runs.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class CoalescedNetworkComputationTest {

    // see MainModelTest
    @BeforeAll
    static void initJavaFxToolkit() {
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        System.setProperty("glass.platform", "Headless");
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException _) {
            // toolkit already started by another test class running in this fork
        }
    }

    private final Network network = IeeeCdfNetworkFactory.create14();
    private final MainModel model = new MainModel();
    private final QueuedExecutor executor = new QueuedExecutor();
    private final ManualDelay delay = new ManualDelay();
    // the inputs captured, one per computation started
    private final AtomicInteger inputs = new AtomicInteger();
    private final List<Integer> results = new CopyOnWriteArrayList<>();
    private CoalescedNetworkComputation<Integer> computation;

    CoalescedNetworkComputationTest() {
        model.addNetwork(network);
    }

    private void create() throws Exception {
        computation = onFx(() -> new CoalescedNetworkComputation<>(model, _ -> {
            // captured on the FX thread
            int input = inputs.incrementAndGet();
            return () -> input;
        }, (_, result) -> results.add(result), executor, delay));
    }

    @Test
    void requestsWhileComputingAreCoalescedIntoOneComputationAfterIt() throws Exception {
        create();
        // a newly shown network: at once
        onFx(() -> computation.request(network));
        assertEquals(1, executor.size());
        assertTrue(model.isBusy(network));

        // edits in a quick succession while it computes, then a pause
        onFx(() -> {
            for (int i = 0; i < 5; i++) {
                computation.request(network);
            }
        });
        assertTrue(delay.isRunning());
        onFx(delay::elapse);
        assertEquals(1, executor.size(), "not restarted");
        assertEquals(1, inputs.get());
        assertTrue(onFx(computation::isPending));

        executor.runNext();
        // the first result outdated, dropped, and computed again, once
        assertEquals(List.of(), results);
        assertEquals(1, executor.size());
        assertEquals(2, inputs.get());

        executor.runNext();
        assertEquals(List.of(2), results);
        assertFalse(onFx(computation::isPending));
        assertFalse(model.isBusy(network));
    }

    @Test
    void resultOfAComputationFinishingWhileARequestWaitsIsDropped() throws Exception {
        create();
        onFx(() -> computation.request(network));
        // an edit, then the computation finishing before the requests pause
        onFx(() -> computation.request(network));
        executor.runNext();
        assertEquals(List.of(), results);
        assertTrue(onFx(computation::isPending));

        onFx(delay::elapse);
        executor.runNext();
        assertEquals(List.of(2), results);
        assertFalse(onFx(computation::isPending));
    }

    @Test
    void cancelledComputationsResultIsDropped() throws Exception {
        create();
        onFx(() -> computation.request(network));
        onFx(computation::cancel);
        executor.runNext();
        assertEquals(List.of(), results);
        assertEquals(0, executor.size());
        assertFalse(onFx(computation::isPending));
        assertFalse(model.isBusy(network));
    }

    // runs on the FX thread, then returns once it has run: the events it posted before (a task's result) have run too
    private static <T> T onFx(Callable<T> callable) throws Exception {
        return WaitForAsyncUtils.asyncFx(callable).get();
    }

    private static void onFx(Runnable runnable) throws Exception {
        WaitForAsyncUtils.asyncFx(runnable).get();
    }

    /**
     * Queues the tasks it is given, run one by one when the test says so.
     */
    private static final class QueuedExecutor implements Executor {
        private final Queue<Runnable> queued = new ArrayDeque<>();

        @Override
        public synchronized void execute(Runnable task) {
            queued.add(task);
        }

        synchronized int size() {
            return queued.size();
        }

        // Returns once it has run and its result has been handled: posted to the FX thread before the task returns,
        // handled there before the next onFx. On a thread of its own, as in a pool: a task posts its SUCCEEDED state
        // before it returns, so the restart that state may lead to interrupts the thread still running it.
        void runNext() throws Exception {
            Runnable task;
            synchronized (this) {
                task = queued.remove();
            }
            Thread thread = new Thread(task);
            thread.start();
            thread.join(Await.HANG_GUARD_SECONDS * 1000);
            assertFalse(thread.isAlive(), "hung");
            onFx(() -> { });
        }
    }

    /**
     * A pause the test ends.
     */
    private static final class ManualDelay implements CoalescedNetworkComputation.Delay {
        private Runnable onElapsed;
        private volatile boolean running;

        @Override
        public void setOnElapsed(Runnable onElapsed) {
            this.onElapsed = onElapsed;
        }

        @Override
        public void playFromStart() {
            running = true;
        }

        @Override
        public void stop() {
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        // on the FX thread, as a PauseTransition's
        void elapse() {
            assertTrue(running);
            running = false;
            onElapsed.run();
        }
    }
}
