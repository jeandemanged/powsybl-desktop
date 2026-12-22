/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import atlantafx.base.controls.Tab;
import atlantafx.base.controls.TabLine;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.notification.NotificationOverlay;
import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import com.powsybl.powsybldesktop.ui.window.TabDrag;
import com.powsybl.powsybldesktop.utils.ListenerManager;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.application.ColorScheme;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A window: its tabs, in the title bar where the platform allows it, above the toolbar and the page of the selected one.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class BrowserWindow extends AbstractDisposableController {

    private static final boolean MAC_OS = System.getProperty("os.name").startsWith("Mac");
    private static final double DEFAULT_WIDTH = 1000;
    private static final double DEFAULT_HEIGHT = 700;

    private final Browser browser;
    private final Stage stage;
    private final TabLine tabLine = new TabLine();
    private final Tooltip newTabTooltip = new Tooltip();
    private final BorderPane root = new BorderPane();
    // the selected tab's page
    private final StackPane pageHost = new StackPane();
    // the application's menu, left of the tabs, always visible
    private final StackPane menuHost = new StackPane();
    // of the selected tab
    private final ListenerManager tabListeners = new ListenerManager();
    private WindowToolBarController toolBar;
    private NotificationOverlay notificationOverlay;
    private BrowserTab selectedTab;

    BrowserWindow(Browser browser, Stage stage) {
        this.browser = Objects.requireNonNull(browser);
        this.stage = Objects.requireNonNull(stage);
        root.setId("browserWindow");
        root.setTop(tabBar());
        BorderPane page = new BorderPane(pageHost);
        page.setId("page");
        root.setCenter(page);
        loadToolBar();

        Scene scene = new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("styles.css")).toExternalForm());
        addShortcuts(scene);
        stage.setTitle(MainModel.APP_TITLE);
        stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream("logo.png"))));
        stage.setScene(scene);
        // else the system's: its light buttons don't show on the title bar of a light theme
        updateTitleBarButtons();
        listenerManager.listen(AppTheme.currentProperty(), (_, _, _) -> updateTitleBarButtons());
        waitForStudies();
        stage.setOnCloseRequest(event -> {
            // closed by the browser, or not at all
            event.consume();
            browser.close(this);
        });

        tabLine.getSelectionModel().selectedItemProperty().addListener((_, _, header) -> {
            if (header != null) {
                onSelected((BrowserTab) header.getUserData());
            }
        });
    }

    private Node tabBar() {
        tabLine.setId("tabLine");
        tabLine.setTabDragPolicy(Tab.DragPolicy.FIXED);
        tabLine.setAnimated(false);
        TabDrag.install(tabLine, (header, place) -> browser.move((BrowserTab) header.getUserData(), place));
        tabLine.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            Tab header = TabDrag.tabAt(tabLine, event);
            if (event.getButton() == MouseButton.MIDDLE && header != null) {
                browser.close((BrowserTab) header.getUserData());
                event.consume();
            }
        });
        Button newTab = new Button(null, new FontIcon("mdi2p-plus"));
        newTab.setId("newTabButton");
        newTab.getStyleClass().addAll("button-icon", "flat");
        newTab.setTooltip(newTabTooltip);
        newTab.setOnAction(_ -> browser.newTab(this));
        menuHost.setMinWidth(Region.USE_PREF_SIZE);
        HBox tabs = new HBox(menuHost, tabLine, newTab);
        tabs.getStyleClass().add("browser-tabs");
        // it covers the title bar, whose background moves the window: so does what is left around the tabs, never nothing
        // (its padding, see styles.css)
        HeaderBar.setDragType(tabs, HeaderDragType.DRAGGABLE);
        if (!Platform.isSupported(ConditionalFeature.EXTENDED_WINDOW)) {
            return tabs;
        }
        stage.initStyle(StageStyle.EXTENDED);
        return new HeaderBar(null, tabs, null);
    }

    // neither clicks nor keys, the shortcuts' included, while a study is saved or loaded
    private void waitForStudies() {
        ReadOnlyBooleanProperty studyInProgress = browser.mainModel().studyInProgressProperty();
        stage.addEventFilter(InputEvent.ANY, event -> {
            if (studyInProgress.get()) {
                event.consume();
            }
        });
        listenerManager.listen(studyInProgress, (_, _, inProgress) -> stage.getScene().setCursor(inProgress ? Cursor.WAIT : null));
    }

    private void updateTitleBarButtons() {
        AppTheme theme = AppTheme.current();
        HeaderBar.setSystemColorScheme(stage, theme != null && theme.isDark() ? ColorScheme.DARK : ColorScheme.LIGHT);
    }

    private void loadToolBar() {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("window-toolbar.fxml"), Messages.bundle());
        toolBar = new WindowToolBarController(browser, this);
        loader.setController(toolBar);
        Parent view;
        try {
            view = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ((BorderPane) root.getCenter()).setTop(view);
        menuHost.getChildren().setAll(toolBar.menu());
        newTabTooltip.setText(Messages.get("browser.tab.new"));
    }

    private void addShortcuts(Scene scene) {
        Map<KeyCombination, Runnable> shortcuts = Map.of(
                new KeyCodeCombination(KeyCode.T, KeyCombination.SHORTCUT_DOWN), () -> browser.newTab(this),
                new KeyCodeCombination(KeyCode.T, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN), () -> browser.reopenClosedTab(this),
                new KeyCodeCombination(KeyCode.W, KeyCombination.SHORTCUT_DOWN), () -> browser.close(selectedTab),
                new KeyCodeCombination(KeyCode.TAB, KeyCombination.CONTROL_DOWN), () -> selectNext(1),
                new KeyCodeCombination(KeyCode.TAB, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN), () -> selectNext(-1),
                new KeyCodeCombination(KeyCode.LEFT, KeyCombination.ALT_DOWN), () -> selectedTab.sceneModel().getHistory().navigateBackward(),
                new KeyCodeCombination(KeyCode.RIGHT, KeyCombination.ALT_DOWN), () -> selectedTab.sceneModel().getHistory().navigateForward());
        // a filter: Ctrl+Tab would move the focus otherwise
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> shortcuts.entrySet().stream()
                .filter(shortcut -> shortcut.getKey().match(event) && !(MAC_OS && movesByWord(event, scene.getFocusOwner())))
                .findFirst()
                .ifPresent(shortcut -> {
                    event.consume();
                    shortcut.getValue().run();
                }));
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getButton() == MouseButton.BACK) {
                selectedTab.sceneModel().getHistory().navigateBackward();
            } else if (event.getButton() == MouseButton.FORWARD) {
                selectedTab.sceneModel().getHistory().navigateForward();
            }
        });
    }

    /**
     * Whether {@code event} moves the caret of the text field focused on macOS, where the key of Back and Forward does.
     */
    static boolean movesByWord(KeyEvent event, Node focused) {
        boolean text = focused instanceof TextInputControl
                || focused instanceof ComboBoxBase<?> comboBox && comboBox.isEditable()
                || focused instanceof Spinner<?> spinner && spinner.isEditable();
        return text && event.isAltDown() && (event.getCode() == KeyCode.LEFT || event.getCode() == KeyCode.RIGHT);
    }

    Stage stage() {
        return stage;
    }

    List<BrowserTab> tabs() {
        return tabLine.getTabs().stream().map(header -> (BrowserTab) header.getUserData()).toList();
    }

    BrowserTab selectedTab() {
        return selectedTab;
    }

    void show() {
        stage.show();
    }

    void focus() {
        stage.toFront();
        stage.requestFocus();
    }

    void add(BrowserTab tab, int index, boolean select) {
        tab.header().setOnCloseRequest(event -> {
            // removed by the browser, or not at all
            event.consume();
            browser.close(tab);
        });
        tabLine.getTabs().add(Math.min(index, tabLine.getTabs().size()), tab.header());
        updateTitles();
        if (select) {
            select(tab);
        }
    }

    void select(BrowserTab tab) {
        tabLine.getSelectionModel().select(tab.header());
    }

    private void selectNext(int step) {
        List<BrowserTab> tabs = tabs();
        select(tabs.get(Math.floorMod(tabs.indexOf(selectedTab) + step, tabs.size())));
    }

    /**
     * Takes {@code tab} out of this window, not disposing it; its neighbour is selected instead.
     */
    void remove(BrowserTab tab) {
        List<BrowserTab> tabs = tabs();
        int index = tabs.indexOf(tab);
        if (tab == selectedTab) {
            if (tabs.size() > 1) {
                select(tabs.get(index + 1 < tabs.size() ? index + 1 : index - 1));
            } else {
                deselect();
            }
        }
        tabLine.getTabs().remove(tab.header());
        updateTitles();
    }

    /**
     * The toolbar gives the selected tab's network only: the tabs give theirs when they don't all show the same.
     */
    void updateTitles() {
        boolean severalNetworks = tabs().stream().map(BrowserTab::shownNetwork).filter(Objects::nonNull).distinct().count() > 1;
        tabs().forEach(tab -> tab.updateTitle(severalNetworks));
    }

    void reorder(BrowserTab tab, int index) {
        int from = tabLine.getTabs().indexOf(tab.header());
        // the place it leaves shifts the following ones
        int to = index > from ? index - 1 : index;
        if (to != from) {
            remove(tab);
            add(tab, to, true);
        }
    }

    private void onSelected(BrowserTab tab) {
        if (tab == selectedTab) {
            return;
        }
        deselect();
        selectedTab = tab;
        tab.setSelected(true);
        pageHost.getChildren().setAll(tab.content());
        stage.titleProperty().bind(tab.header().textProperty().map(title -> title + " - " + MainModel.APP_TITLE));
        toolBar.setTab(tab, tabListeners);
    }

    private void deselect() {
        if (selectedTab != null) {
            tabListeners.dispose();
            stage.titleProperty().unbind();
            selectedTab.setSelected(false);
            pageHost.getChildren().clear();
            selectedTab = null;
        }
    }

    boolean contains(Point2D place) {
        return TabDrag.isDropWindow(stage, place.getX(), place.getY());
    }

    /**
     * Where a tab dropped at {@code place} goes: among the tabs if over them, else last.
     */
    int dropIndex(Point2D place) {
        return TabDrag.dropIndex(tabLine, place);
    }

    void setNotificationsPanel(Node panel) {
        ((BorderPane) root.getCenter()).setRight(panel);
    }

    boolean showsNotification(Notification notification) {
        return notificationOverlay != null && notificationOverlay.shows(notification);
    }

    void showNotification(Notification notification) {
        overlay().show(notification);
    }

    void replaceNotification(Notification previous, Notification current) {
        overlay().replace(previous, current);
    }

    void removeNotification(Notification notification) {
        if (notificationOverlay != null) {
            notificationOverlay.remove(notification);
        }
    }

    // created with the first notification
    private NotificationOverlay overlay() {
        if (notificationOverlay == null) {
            notificationOverlay = new NotificationOverlay(stage, browser.mainModel().getNotificationsModel()::remove);
        }
        return notificationOverlay;
    }

    /**
     * Loads the toolbar and the pages again, in another language.
     */
    void reload() {
        tabListeners.dispose();
        toolBar.dispose();
        setNotificationsPanel(null);
        loadToolBar();
        tabs().forEach(BrowserTab::reload);
        updateTitles();
        toolBar.setTab(selectedTab, tabListeners);
    }

    @Override
    public void dispose() {
        super.dispose();
        deselect();
        toolBar.dispose();
        if (notificationOverlay != null) {
            notificationOverlay.dispose();
        }
    }
}
