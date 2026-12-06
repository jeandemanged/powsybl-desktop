/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.iidm.network.Network;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.util.Duration;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * A view's computation reading a network in the background, an {@link AbstractNetworkTask} (the network busy while it
 * runs), requested again on every change of what it depends on (e.g. the contingencies of the enabled contingency
 * lists, after every edit of a list). A computation is never restarted: a cancelled task's work keeps running, the
 * network busy, since most PowSyBl calls ignore interruption, so restarting on every edit would pile them up and keep
 * the network busy all along. The requests made while one runs are coalesced into a single computation after it, its
 * result dropped, and the requests following each other quickly (check boxes ticked one after the other) wait until
 * they pause. The first request for a network computes at once. FX thread only.
 *
 * @param <V> the computation's result
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class CoalescedNetworkComputation<V> {

    static final Duration DELAY = Duration.millis(250);

    private final Service<V> service;
    private final Delay delay;
    // the network last requested, null when cancelled
    private Network requested;
    // the network of the computation running, or last run
    private Network computing;
    // requested while computing: the result is outdated
    private boolean stale;

    /**
     * @param work     called on the FX thread for the requested network, capturing its inputs there; its callable is
     *                 called off the FX thread
     * @param onResult called on the FX thread with the network and the result of its latest request
     */
    public CoalescedNetworkComputation(MainModel mainModel, Function<Network, Callable<V>> work, BiConsumer<Network, V> onResult) {
        this(mainModel, work, onResult, null, Delay.pause(DELAY));
    }

    /**
     * @param executor runs the computations; null for JavaFX's {@link Service} default
     * @param delay    the pause the requests following each other wait for
     */
    CoalescedNetworkComputation(MainModel mainModel, Function<Network, Callable<V>> work, BiConsumer<Network, V> onResult,
                                Executor executor, Delay delay) {
        Objects.requireNonNull(mainModel);
        Objects.requireNonNull(work);
        Objects.requireNonNull(onResult);
        this.delay = Objects.requireNonNull(delay);
        service = new Service<>() {
            @Override
            protected Task<V> createTask() {
                computing = requested;
                Callable<V> callable = work.apply(computing);
                return new AbstractNetworkTask<>(mainModel, computing) {
                    @Override
                    protected V compute() throws Exception {
                        return callable.call();
                    }
                };
            }
        };
        if (executor != null) {
            service.setExecutor(executor);
        }
        service.setOnSucceeded(_ -> {
            // a request made while it ran, waiting for the requests to pause, computes again: this result is outdated
            if (!computeAgainIfStale() && computing == requested && !delay.isRunning()) {
                onResult.accept(computing, service.getValue());
            }
        });
        service.setOnFailed(_ -> {
            UnexpectedErrors.report(service.getException());
            computeAgainIfStale();
        });
        delay.setOnElapsed(this::start);
    }

    /**
     * Computes for {@code network} (not null): at once when it isn't the network last requested, otherwise once the
     * requests pause.
     */
    public void request(Network network) {
        Objects.requireNonNull(network);
        if (network != requested) {
            requested = network;
            delay.stop();
            start();
        } else {
            delay.playFromStart();
        }
    }

    /**
     * Drops the pending requests and the result of the computation running, if any.
     */
    public void cancel() {
        requested = null;
        stale = false;
        delay.stop();
        service.cancel();
    }

    /**
     * Whether a requested result is still to come.
     */
    public boolean isPending() {
        return service.isRunning() || stale || delay.isRunning();
    }

    private void start() {
        if (service.isRunning()) {
            stale = true;
        } else {
            service.restart();
        }
    }

    private boolean computeAgainIfStale() {
        if (!stale) {
            return false;
        }
        stale = false;
        if (requested != null) {
            service.restart();
        }
        return true;
    }

    /**
     * A pause, restarted by every request for the same network: a {@link PauseTransition} in the application, one a test
     * ends when it chooses, so that what it checks doesn't depend on how fast the machine runs.
     */
    interface Delay {

        void setOnElapsed(Runnable onElapsed);

        void playFromStart();

        void stop();

        boolean isRunning();

        static Delay pause(Duration duration) {
            PauseTransition pause = new PauseTransition(duration);
            return new Delay() {
                @Override
                public void setOnElapsed(Runnable onElapsed) {
                    pause.setOnFinished(_ -> onElapsed.run());
                }

                @Override
                public void playFromStart() {
                    pause.playFromStart();
                }

                @Override
                public void stop() {
                    pause.stop();
                }

                @Override
                public boolean isRunning() {
                    return pause.getStatus() == Animation.Status.RUNNING;
                }
            };
        }
    }
}
