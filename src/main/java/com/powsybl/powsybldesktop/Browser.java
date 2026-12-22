/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.UnexpectedErrors;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.window.Navigator;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import com.powsybl.powsybldesktop.utils.LanguagePreferences;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.ButtonType;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The application's windows, all alike, each with its tabs, as a web browser's: opens pages in them, moves tabs from one
 * to another, and exits with the last one closed.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class Browser extends AbstractDisposableController implements Navigator {

    private static final int MAX_CLOSED_TABS = 20;
    private static final double CASCADE = 30;

    private final MainModel mainModel;
    private final NetworkJobs networkJobs;
    // the most recently focused last
    private final List<BrowserWindow> windows = new ArrayList<>();
    // each one's history, the most recently closed last
    private final Deque<List<Route>> closedTabs = new ArrayDeque<>();
    private TabDialog<ButtonType> exitDialog;
    // the tab it is shown in
    private BrowserTab exitTab;

    Browser(MainModel mainModel) {
        this.mainModel = Objects.requireNonNull(mainModel);
        this.networkJobs = new NetworkJobs(mainModel, this::openLogs);
        UnexpectedErrors.install(mainModel, this::openLogs);
        listenerManager.listen(mainModel.getNotificationsModel().getNotifications(), (ListChangeListener<Notification>) this::onNotifications);
    }

    private void openLogs(OpenTarget target) {
        open(activeTab().sceneModel(), mainModel.getRoutes().page(Page.LOGS), target);
    }

    MainModel mainModel() {
        return mainModel;
    }

    NetworkJobs networkJobs() {
        return networkJobs;
    }

    List<BrowserWindow> windows() {
        return List.copyOf(windows);
    }

    /**
     * The window last focused.
     */
    BrowserWindow activeWindow() {
        return windows.getLast();
    }

    BrowserTab activeTab() {
        return activeWindow().selectedTab();
    }

    /**
     * Opens the first window, in {@code stage}, on the networks page.
     */
    void start(Stage stage) {
        BrowserWindow window = createWindow(stage);
        window.add(createTab(null, home(null)), 0, true);
        window.show();
    }

    private BrowserWindow createWindow(Stage stage) {
        BrowserWindow window = new BrowserWindow(this, stage);
        windows.add(window);
        stage.focusedProperty().addListener((_, _, focused) -> {
            if (focused && windows.remove(window)) {
                windows.add(window);
            }
        });
        return window;
    }

    // from: the tab it is opened from, null if none
    private BrowserTab createTab(SceneModel from, Route route) {
        SceneModel sceneModel = new SceneModel(mainModel, this);
        if (from != null) {
            sceneModel.copySettings(from);
        }
        BrowserTab tab = new BrowserTab(sceneModel, networkJobs::ensureSearchIndex, () -> windows.forEach(BrowserWindow::updateTitles));
        sceneModel.navigate(route);
        return tab;
    }

    private Route home(SceneModel sceneModel) {
        return mainModel.getRoutes().page(Page.NETWORKS, sceneModel == null ? null : sceneModel.getNetwork());
    }

    @Override
    public void open(SceneModel source, Route route, OpenTarget target) {
        BrowserTab shown = windows.stream().map(BrowserWindow::selectedTab)
                .filter(tab -> tab.sceneModel() == source)
                .findFirst().orElseGet(this::activeTab);
        BrowserWindow window = windowOf(shown);
        switch (target.kind()) {
            case CURRENT_TAB -> shown.sceneModel().navigate(route);
            case BACKGROUND_TAB -> window.add(createTab(shown.sceneModel(), route), window.tabs().indexOf(shown) + 1, false);
            case NEW_WINDOW -> openWindow(createTab(shown.sceneModel(), route), window, null);
            case DROP -> drop(createTab(shown.sceneModel(), route), window, new Point2D(target.screenX(), target.screenY()));
        }
    }

    private BrowserWindow windowOf(BrowserTab tab) {
        return windows.stream().filter(window -> window.tabs().contains(tab)).findFirst().orElseThrow();
    }

    private void drop(BrowserTab tab, BrowserWindow from, Point2D place) {
        BrowserWindow target = windowAt(place);
        if (target == null) {
            openWindow(tab, from, place);
        } else {
            target.add(tab, target.dropIndex(place), true);
            target.focus();
        }
    }

    // the last focused, windows' order on the screen being unknown
    private BrowserWindow windowAt(Point2D place) {
        return windows.reversed().stream().filter(window -> window.contains(place)).findFirst().orElse(null);
    }

    // place: null beside the window it comes from
    private void openWindow(BrowserTab tab, BrowserWindow from, Point2D place) {
        Stage stage = new Stage();
        stage.setWidth(from.stage().getWidth());
        stage.setHeight(from.stage().getHeight());
        moveTo(stage, place == null ? new Point2D(from.stage().getX() + CASCADE, from.stage().getY() + CASCADE) : place);
        BrowserWindow window = createWindow(stage);
        window.add(tab, 0, true);
        window.show();
    }

    // as close to place as the screen it is on holds the whole window
    private static void moveTo(Stage stage, Point2D place) {
        Rectangle2D screen = Screen.getScreensForRectangle(place.getX(), place.getY(), 1, 1).stream()
                .findFirst().orElseGet(Screen::getPrimary).getVisualBounds();
        stage.setX(Math.max(screen.getMinX(), Math.min(place.getX(), screen.getMaxX() - stage.getWidth())));
        stage.setY(Math.max(screen.getMinY(), Math.min(place.getY(), screen.getMaxY() - stage.getHeight())));
    }

    /**
     * Moves {@code tab} where it was dropped: in its window, in another, or in a new one.
     */
    void move(BrowserTab tab, Point2D place) {
        BrowserWindow from = windowOf(tab);
        BrowserWindow target = windowAt(place);
        if (target == null && from.tabs().size() == 1) {
            // a new window would be the same one, there
            moveTo(from.stage(), place);
            return;
        }
        if (target == from) {
            from.reorder(tab, from.dropIndex(place));
            return;
        }
        from.remove(tab);
        drop(tab, from, place);
        if (from.tabs().isEmpty()) {
            closeEmpty(from);
        }
    }

    void newTab(BrowserWindow window) {
        SceneModel from = window.selectedTab().sceneModel();
        window.add(createTab(from, home(from)), window.tabs().size(), true);
    }

    void close(BrowserTab tab) {
        BrowserWindow window = windowOf(tab);
        if (window.tabs().size() == 1) {
            close(window);
            return;
        }
        window.remove(tab);
        dispose(tab);
    }

    /**
     * Closes {@code window} and its tabs; the last one exits the application, unless the user declines.
     */
    void close(BrowserWindow window) {
        if (mainModel.studyInProgressProperty().get()) {
            // see MainModel.studyInProgressProperty
            return;
        }
        if (windows.size() == 1) {
            exit();
            return;
        }
        List.copyOf(window.tabs()).forEach(tab -> {
            window.remove(tab);
            dispose(tab);
        });
        closeEmpty(window);
    }

    private void closeEmpty(BrowserWindow window) {
        windows.remove(window);
        window.dispose();
        window.stage().close();
    }

    private void dispose(BrowserTab tab) {
        closedTabs.addLast(List.copyOf(tab.sceneModel().getHistory().getPast()));
        if (closedTabs.size() > MAX_CLOSED_TABS) {
            closedTabs.removeFirst();
        }
        tab.dispose();
    }

    /**
     * Opens the last closed tab again in {@code window}, with its history: what is left of it, its networks and
     * equipment possibly removed since.
     */
    void reopenClosedTab(BrowserWindow window) {
        while (!closedTabs.isEmpty()) {
            List<Route> history = closedTabs.removeLast().stream().map(mainModel.getRoutes()::surviving).filter(Objects::nonNull).toList();
            if (!history.isEmpty()) {
                BrowserTab tab = createTab(window.selectedTab().sceneModel(), history.getFirst());
                history.stream().skip(1).forEach(tab.sceneModel()::navigate);
                window.add(tab, window.tabs().size(), true);
                return;
            }
        }
    }

    /**
     * Exits the application, once the user confirmed: nothing tracks whether a network was changed since it was loaded, so
     * any loaded network may hold unsaved data.
     */
    void exit() {
        if (mainModel.getNetworks().isEmpty() || !mainModel.getParametersModel().getGuiParameters().isConfirmExit()) {
            Platform.exit();
        } else if (exitDialog == null || !exitDialog.isShowing()) {
            activeWindow().focus();
            exitTab = activeTab();
            exitDialog = TabDialog.question(exitTab.sceneModel(), Messages.get("main.exit.confirmMessage"), null, ButtonType.YES, ButtonType.NO)
                    .onResult(_ -> Platform.exit()).show();
        } else {
            // asked already, in a tab left since
            BrowserWindow window = windowOf(exitTab);
            window.select(exitTab);
            window.focus();
        }
    }

    /**
     * Shows every window and page in another language: their texts are resolved once, when they are loaded.
     */
    void setLanguage(Locale locale) {
        LanguagePreferences.save(locale);
        Locale.setDefault(locale);
        windows.forEach(BrowserWindow::reload);
    }

    private void onNotifications(ListChangeListener.Change<? extends Notification> change) {
        while (change.next()) {
            if (change.wasReplaced()) {
                for (int i = 0; i < change.getRemovedSize(); i++) {
                    Notification previous = change.getRemoved().get(i);
                    windows.stream().filter(window -> window.showsNotification(previous)).findFirst().orElseGet(this::activeWindow)
                            .replaceNotification(previous, change.getList().get(change.getFrom() + i));
                }
            } else if (change.wasAdded()) {
                // besides RUNNING ones, errors are added directly, and so is the outcome of a run whose RUNNING
                // notification was dismissed (see NotificationsModel.replace)
                change.getAddedSubList().forEach(notification -> activeWindow().showNotification(notification));
            } else if (change.wasRemoved()) {
                change.getRemoved().forEach(notification -> windows.forEach(window -> window.removeNotification(notification)));
            }
        }
    }

    @Override
    public void dispose() {
        super.dispose();
        networkJobs.dispose();
        List.copyOf(windows).forEach(window -> {
            List.copyOf(window.tabs()).forEach(BrowserTab::dispose);
            closeEmpty(window);
        });
    }
}
