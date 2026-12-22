/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.navigation;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * A tab's navigation history: a view's selections of a page, container or inner tab are entries of their own, a table's
 * selected row only updates the current one.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class NavigationHistory {
    private static final int MAX_PAST_SIZE = 30;

    private final ObservableList<Route> modifiablePast = FXCollections.observableArrayList();
    private final ObservableList<Route> modifiableFuture = FXCollections.observableArrayList();
    // Unmodifiable views, cached rather than wrapped on every getter call: the wrapper forwards
    // changes via a WeakListChangeListener on the backing list, so a fresh, unreferenced wrapper
    // is liable to be garbage-collected and silently stop forwarding to whoever listens on it.
    private final ObservableList<Route> past = FXCollections.unmodifiableObservableList(modifiablePast);
    private final ObservableList<Route> future = FXCollections.unmodifiableObservableList(modifiableFuture);
    private final ObjectProperty<Route> currentRoute = new SimpleObjectProperty<>();

    /**
     * The last route navigated to, for the view to show it. What the view then records or replaces itself doesn't change
     * it, see {@link #getCurrent}.
     */
    public ObjectProperty<Route> currentRouteProperty() {
        return currentRoute;
    }

    public void navigate(Route route, boolean notify) {
        Objects.requireNonNull(route);
        if (!modifiablePast.isEmpty() && modifiablePast.getLast().equals(route)) {
            return;
        }
        // before it is shown: the view then replaces this entry, not the one left, e.g. for the row it selects
        modifiablePast.add(route);
        while (modifiablePast.size() > MAX_PAST_SIZE) {
            modifiablePast.removeFirst();
        }
        modifiableFuture.clear();
        if (notify) {
            dispatch(route);
        }
    }

    public void navigate(Route route) {
        navigate(route, true);
    }

    // Routes are records, and this property is only
    // ever read via a ChangeListener (BrowserTab) - JavaFX suppresses that listener when the new value
    // content-equals the currently held one (e.g. navigating back to a container+tab that was itself the
    // last *notified* route, with only notify=false pushes in between), silently dropping the navigation.
    // Routing every dispatch through a transient null forces the listener to fire regardless of equality.
    private void dispatch(Route route) {
        currentRoute.setValue(null);
        currentRoute.setValue(route);
    }

    /**
     * What is shown: the last entry navigated to, recorded or replaced; null before the first one.
     */
    public Route getCurrent() {
        return modifiablePast.isEmpty() ? null : modifiablePast.getLast();
    }

    /**
     * Replaces the current entry without navigating, e.g. for a row selected in the view shown.
     */
    public void replaceCurrent(Route route) {
        Objects.requireNonNull(route);
        if (modifiablePast.isEmpty()) {
            modifiablePast.add(route);
        } else if (!modifiablePast.getLast().equals(route)) {
            modifiablePast.set(modifiablePast.size() - 1, route);
        }
    }

    /**
     * The entries up to the current one, the current one last.
     */
    public ObservableList<Route> getPast() {
        return past;
    }

    public ObservableList<Route> getFuture() {
        return future;
    }

    public void navigateBackward() {
        if (modifiablePast.size() > 1) {
            navigateBackwardToIndex(modifiablePast.size() - 2);
        }
    }

    public void navigateForward() {
        if (!modifiableFuture.isEmpty()) {
            navigateForwardToIndex(modifiableFuture.size() - 1);
        }
    }

    public void navigateBackwardToIndex(int index) {
        if (index < 0 || index >= modifiablePast.size() - 1) {
            return;
        }
        while (modifiablePast.size() - 1 > index) {
            modifiableFuture.add(modifiablePast.removeLast());
        }
        dispatch(modifiablePast.getLast());
    }

    public void navigateForwardToIndex(int index) {
        if (index < 0 || index >= modifiableFuture.size()) {
            return;
        }
        while (modifiableFuture.size() - 1 >= index) {
            modifiablePast.add(modifiableFuture.removeLast());
        }
        dispatch(modifiablePast.getLast());
    }

    /**
     * Replaces every entry by {@code update}'s result (e.g. for a renamed equipment), or forgets it if null (e.g. of a
     * removed network). Only navigates if the current one is forgotten: to the previous entry left, else to {@code home}.
     */
    public void update(UnaryOperator<Route> update, Supplier<Route> home) {
        if (modifiablePast.isEmpty()) {
            return;
        }
        boolean currentForgotten = update.apply(getCurrent()) == null;
        List<Route> updatedPast = updated(modifiablePast, update);
        if (updatedPast.isEmpty()) {
            updatedPast.add(home.get());
        }
        if (!updatedPast.equals(modifiablePast)) {
            modifiablePast.setAll(updatedPast);
        }
        List<Route> updatedFuture = updated(modifiableFuture, update);
        if (!updatedFuture.equals(modifiableFuture)) {
            modifiableFuture.setAll(updatedFuture);
        }
        if (currentForgotten) {
            dispatch(getCurrent());
        }
    }

    // consecutive entries made equal are merged
    private static List<Route> updated(List<Route> entries, UnaryOperator<Route> update) {
        List<Route> result = new ArrayList<>();
        for (Route entry : entries) {
            Route updated = update.apply(entry);
            if (updated != null && (result.isEmpty() || !result.getLast().equals(updated))) {
                result.add(updated);
            }
        }
        return result;
    }
}
