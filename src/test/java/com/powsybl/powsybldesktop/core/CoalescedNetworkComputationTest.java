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
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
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

    @Test
    void requestsWhileComputingAreCoalescedIntoOneComputationAfterIt() throws Exception {
        MainModel model = new MainModel();
        model.addNetwork(network);
        AtomicInteger inputs = new AtomicInteger();
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxRunning = new AtomicInteger();
        CountDownLatch computing = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        List<Integer> results = new CopyOnWriteArrayList<>();
        CoalescedNetworkComputation<?>[] computation = new CoalescedNetworkComputation<?>[1];
        WaitForAsyncUtils.asyncFx(() -> {
            CoalescedNetworkComputation<Integer> created = new CoalescedNetworkComputation<>(model, _ -> {
                // captured on the FX thread
                int input = inputs.incrementAndGet();
                return () -> {
                    maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
                    computing.countDown();
                    // ignores interruption, like most PowSyBl calls
                    while (finish.getCount() > 0) {
                        Thread.onSpinWait();
                    }
                    running.decrementAndGet();
                    return input;
                };
            }, (_, result) -> results.add(result));
            computation[0] = created;
            // a newly shown network: at once
            created.request(network);
        }).get();
        assertTrue(computing.await(5, TimeUnit.SECONDS));

        // edits in a quick succession while it computes
        WaitForAsyncUtils.asyncFx(() -> {
            for (int i = 0; i < 5; i++) {
                computation[0].request(network);
            }
        }).get();
        Thread.sleep((long) CoalescedNetworkComputation.DELAY.toMillis() * 2);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(1, inputs.get(), "not restarted");
        assertTrue(WaitForAsyncUtils.asyncFx(computation[0]::isPending).get());

        finish.countDown();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !WaitForAsyncUtils.asyncFx(computation[0]::isPending).get());
        WaitForAsyncUtils.waitForFxEvents();
        // the first result outdated, dropped
        assertEquals(List.of(2), results);
        assertEquals(2, inputs.get());
        assertEquals(1, maxRunning.get());
        assertFalse(model.isBusy(network));
    }

    @Test
    void resultOfAComputationFinishingWhileARequestWaitsIsDropped() throws Exception {
        MainModel model = new MainModel();
        model.addNetwork(network);
        AtomicInteger inputs = new AtomicInteger();
        CountDownLatch computing = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        List<Integer> results = new CopyOnWriteArrayList<>();
        CoalescedNetworkComputation<?>[] computation = new CoalescedNetworkComputation<?>[1];
        WaitForAsyncUtils.asyncFx(() -> {
            CoalescedNetworkComputation<Integer> created = new CoalescedNetworkComputation<>(model, _ -> {
                int input = inputs.incrementAndGet();
                return () -> {
                    computing.countDown();
                    assertTrue(input > 1 || finish.await(5, TimeUnit.SECONDS));
                    return input;
                };
            }, (_, result) -> results.add(result));
            computation[0] = created;
            created.request(network);
        }).get();
        assertTrue(computing.await(5, TimeUnit.SECONDS));

        // an edit, then the computation finishing before the requests pause
        WaitForAsyncUtils.asyncFx(() -> {
            computation[0].request(network);
            finish.countDown();
        }).get();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !WaitForAsyncUtils.asyncFx(computation[0]::isPending).get());
        WaitForAsyncUtils.waitForFxEvents();
        // the first result outdated, dropped
        assertEquals(List.of(2), results);
    }
}
