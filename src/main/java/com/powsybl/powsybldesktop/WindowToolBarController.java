/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.navigation.NavigationHistory;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.controls.FullRowMenuItems;
import com.powsybl.powsybldesktop.ui.notification.NotificationsController;
import com.powsybl.powsybldesktop.ui.parameters.ParametersController;
import com.powsybl.powsybldesktop.ui.study.StudyCommands;
import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import com.powsybl.powsybldesktop.ui.window.Links;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Labels;
import com.powsybl.powsybldesktop.utils.ListenerManager;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import com.powsybl.powsybldesktop.utils.UserGuide;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * A window's toolbar, acting on its selected tab: history, network, pages, computations, and the application's menu.
 * Its entries leading to a page are {@link Links links}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class WindowToolBarController extends AbstractDisposableController {
    private static final Logger LOGGER = LoggerFactory.getLogger(WindowToolBarController.class);

    private static final List<Page> TABLES = List.of(Page.NETWORK_TABLE_SUBSTATIONS, Page.NETWORK_TABLE_VOLTAGE_LEVELS,
            Page.NETWORK_TABLE_BUSBAR_SECTIONS, Page.NETWORK_TABLE_BUSES_BUS_VIEW, Page.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW,
            Page.NETWORK_TABLE_GENERATORS, Page.NETWORK_TABLE_BATTERIES, Page.NETWORK_TABLE_LOADS, Page.NETWORK_TABLE_LINES,
            Page.NETWORK_TABLE_TIE_LINES, Page.NETWORK_TABLE_BOUNDARY_LINES, Page.NETWORK_TABLE_TRANSFORMERS,
            Page.NETWORK_TABLE_SHUNT_COMPENSATORS, Page.NETWORK_TABLE_STATIC_VAR_COMPENSATORS, Page.NETWORK_TABLE_HVDC_LINES,
            Page.NETWORK_TABLE_VSC_CONVERTER_STATIONS, Page.NETWORK_TABLE_LCC_CONVERTER_STATIONS, Page.NETWORK_TABLE_GROUNDS);
    private static final List<Page> OTHER_TABLES = List.of(Page.NETWORK_TABLE_AREAS, Page.NETWORK_TABLE_OVERLOAD_MANAGEMENT_SYSTEMS,
            Page.NETWORK_TABLE_VOLTAGE_ANGLE_LIMITS);
    private static final List<Page> RESULTS = List.of(Page.NETWORK_TABLE_COMPONENTS, Page.NETWORK_TABLE_VIOLATIONS,
            Page.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS, Page.NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS, Page.NETWORK_TABLE_RAO_RESULTS);

    @FXML
    private Button backwardButton;
    @FXML
    private Button forwardButton;
    @FXML
    private MenuButton networkButton;
    @FXML
    private Tooltip networkTooltip;
    @FXML
    private Button networksButton;
    @FXML
    private Button substationsButton;
    @FXML
    private Button mapButton;
    @FXML
    private SplitMenuButton inputsButton;
    @FXML
    private MenuButton resultsButton;
    @FXML
    private MenuButton tablesButton;
    @FXML
    private SplitMenuButton parametersButton;
    @FXML
    private SplitMenuButton diagnosticsButton;
    @FXML
    private ToggleButton notificationsButton;
    @FXML
    private MenuButton menuButton;
    @FXML
    private Menu recentStudiesMenu;
    @FXML
    private Menu languageMenu;
    @FXML
    private Menu themeMenu;
    @FXML
    private Menu helpMenu;
    @FXML
    private MenuItem userGuidePdfItem;
    @FXML
    private MenuItem userGuideHtmlItem;

    private final Browser browser;
    private final BrowserWindow window;
    private final MainModel mainModel;
    private final UserGuide userGuide = UserGuide.locate();
    private final ObjectProperty<Page> shownPage = new SimpleObjectProperty<>();
    private Parent notificationsView;
    private NotificationsController notificationsController;

    WindowToolBarController(Browser browser, BrowserWindow window) {
        this.browser = Objects.requireNonNull(browser);
        this.window = Objects.requireNonNull(window);
        this.mainModel = browser.mainModel();
    }

    @FXML
    private void initialize() {
        installLink(networksButton, () -> page(Page.NETWORKS));
        installLink(substationsButton, () -> page(Page.SUBSTATIONS));
        installLink(mapButton, () -> page(Page.MAP));
        initLastUsedPageButton(inputsButton, List.of(
                new MenuPage(Page.CONTINGENCIES, "mdi2f-flash-off"),
                new MenuPage(Page.LIMIT_SCALINGS, "mdi2t-tune-vertical"),
                new MenuPage(Page.SENSITIVITY_FACTORS, "mdi2m-matrix"),
                new MenuPage(Page.CRAC, "mdi2s-shield-alert-outline")));
        initLastUsedPageButton(diagnosticsButton, List.of(
                new MenuPage(Page.REPORTS, "mdi2f-file-check"),
                new MenuPage(Page.LOGS, "mdi2f-file-alert")));
        RESULTS.forEach(page -> resultsButton.getItems().add(pageItem(page, resultsButton::hide)));
        TABLES.forEach(page -> tablesButton.getItems().add(pageItem(page, tablesButton::hide)));
        tablesButton.getItems().add(new SeparatorMenuItem());
        OTHER_TABLES.forEach(page -> tablesButton.getItems().add(pageItem(page, tablesButton::hide)));
        initParametersMenu();
        networkButton.setOnShowing(_ -> updateNetworkItems());
        // for the button to open its menu at all
        updateNetworkItems();
        listenerManager.listen(mainModel.getNetworks(), (ListChangeListener<Network>) _ -> updateNetworkItems());

        listenerManager.listen(mainModel.getRecentStudies().getFiles(), (ListChangeListener<Path>) _ -> updateRecentStudiesMenu());
        updateRecentStudiesMenu();
        initLanguageMenu();
        initThemeMenu();
        userGuidePdfItem.setDisable(userGuide.pdf().isEmpty());
        userGuideHtmlItem.setDisable(userGuide.html().isEmpty());
        helpMenu.getItems().addAll(pageItem(Page.MEMORY, menuButton::hide), pageItem(Page.ABOUT, menuButton::hide));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("ui/notification/notifications-view.fxml"), Messages.bundle());
        try {
            notificationsView = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        notificationsController = loader.getController();
        notificationsController.setMainModel(mainModel);
        notificationsButton.setSelected(mainModel.getNotificationsModel().isPanelOpen());
        window.setNotificationsPanel(notificationsButton.isSelected() ? notificationsView : null);

        backwardButton.setOnContextMenuRequested(event -> showHistoryMenu(backwardButton, event, history().getPast(), 1, history()::navigateBackwardToIndex));
        forwardButton.setOnContextMenuRequested(event -> showHistoryMenu(forwardButton, event, history().getFuture(), 0, history()::navigateForwardToIndex));
    }

    /**
     * Follows {@code tab}, now the selected one.
     *
     * @param tabListeners to detach once another one is
     */
    void setTab(BrowserTab tab, ListenerManager tabListeners) {
        SceneModel sceneModel = tab.sceneModel();
        NavigationHistory history = sceneModel.getHistory();
        backwardButton.disableProperty().bind(Bindings.size(history.getPast()).lessThanOrEqualTo(1));
        forwardButton.disableProperty().bind(Bindings.isEmpty(history.getFuture()));
        tabListeners.listen(sceneModel.networkProperty(), (_, _, _) -> updateNetworkButton());
        updateNetworkButton();
        tabListeners.listen(history.getPast(), (ListChangeListener<Route>) _ -> updateShownPage());
        updateShownPage();
    }

    private SceneModel sceneModel() {
        return window.selectedTab().sceneModel();
    }

    private NavigationHistory history() {
        return sceneModel().getHistory();
    }

    private void updateShownPage() {
        Route current = history().getCurrent();
        if (current != null) {
            shownPage.set(mainModel.getRoutes().pageOf(current));
        }
    }

    private Route page(Page page) {
        return mainModel.getRoutes().page(page, sceneModel().getNetwork());
    }

    private void open(Route route, OpenTarget target) {
        sceneModel().open(route, target);
    }

    private void installLink(Node node, Supplier<Route> route) {
        Links.install(node, target -> open(route.get(), target));
    }

    private MenuItem pageItem(Page page, Runnable hideMenu) {
        return Links.menuItem(FullRowMenuItems.create(Messages.get(page.labelKey()), null), hideMenu, target -> open(page(page), target));
    }

    private record MenuPage(Page page, String iconLiteral) {
    }

    /**
     * Fills a split button's menu with pages; the button itself opens the last one used.
     */
    private void initLastUsedPageButton(SplitMenuButton button, List<MenuPage> pages) {
        ObjectProperty<MenuPage> lastUsed = new SimpleObjectProperty<>(pages.getFirst());
        shownPage.subscribe(shown -> pages.stream().filter(page -> page.page() == shown).findFirst().ifPresent(lastUsed::set));
        Tooltip tooltip = new Tooltip();
        button.setTooltip(tooltip);
        lastUsed.subscribe(page -> {
            button.setGraphic(new FontIcon(page.iconLiteral()));
            tooltip.setText(Messages.get(page.page().labelKey()));
        });
        installLink(button, () -> page(lastUsed.get().page()));
        for (MenuPage page : pages) {
            CustomMenuItem item = FullRowMenuItems.create(Messages.get(page.page().labelKey()), new FontIcon(page.iconLiteral()));
            button.getItems().add(Links.menuItem(item, button::hide, target -> {
                lastUsed.set(page);
                open(page(page.page()), target);
            }));
        }
    }

    private void initParametersMenu() {
        installLink(parametersButton, () -> page(Page.PARAMETERS));
        int index = 0;
        for (List<String> group : ParametersController.tabTitleGroups()) {
            if (index > 0) {
                parametersButton.getItems().add(new SeparatorMenuItem());
            }
            for (String title : group) {
                Route route = mainModel.getRoutes().parameters(index);
                parametersButton.getItems().add(Links.menuItem(FullRowMenuItems.create(title, null), parametersButton::hide, target -> open(route, target)));
                index++;
            }
        }
    }

    private void updateNetworkButton() {
        Network network = sceneModel().getNetwork();
        String label = network == null ? Messages.get("browser.network.none") : Labels.networkLabel(network);
        networkButton.setText(label);
        // the button's text is cut if long
        networkTooltip.setText(label + "\n" + Messages.get("browser.network.tooltip"));
    }

    // the loaded networks, each followed by its subnetworks
    private void updateNetworkItems() {
        networkButton.setDisable(mainModel.getNetworks().isEmpty());
        List<MenuItem> items = new ArrayList<>();
        for (Network network : mainModel.getNetworks()) {
            items.add(networkItem(network, ""));
            network.getSubnetworks().forEach(subnetwork -> items.add(networkItem(subnetwork, "    ")));
        }
        networkButton.getItems().setAll(items);
    }

    private MenuItem networkItem(Network network, String indent) {
        return Links.menuItem(FullRowMenuItems.create(indent + Labels.networkLabel(network), null), networkButton::hide, target -> {
            Route route = mainModel.getRoutes().switchNetwork(history().getCurrent(), network);
            if (target.kind() == OpenTarget.Kind.CURRENT_TAB) {
                // also for the pages showing no network
                sceneModel().setNetwork(network);
            }
            open(route, target);
        });
    }

    private void updateRecentStudiesMenu() {
        List<Path> files = mainModel.getRecentStudies().getFiles();
        recentStudiesMenu.setDisable(files.isEmpty());
        List<MenuItem> items = new ArrayList<>();
        for (Path file : files) {
            // a CustomMenuItem for the tooltip, a plain MenuItem having none, clickable on its whole row
            CustomMenuItem item = FullRowMenuItems.create(file.getFileName().toString(), null);
            FullRowMenuItems.label(item).setTooltip(new Tooltip(file.toString()));
            item.setOnAction(_ -> StudyCommands.loadRecent(window.stage(), sceneModel(), file));
            items.add(item);
        }
        items.add(new SeparatorMenuItem());
        MenuItem clear = new MenuItem(Messages.get("main.menu.file.recentStudies.clear"));
        clear.setOnAction(_ -> mainModel.getRecentStudies().clear());
        items.add(clear);
        recentStudiesMenu.getItems().setAll(items);
    }

    private void initLanguageMenu() {
        ToggleGroup group = new ToggleGroup();
        for (Locale locale : List.of(Locale.ENGLISH, Locale.FRENCH)) {
            // its own name, not translated
            String name = locale.getDisplayLanguage(locale);
            RadioMenuItem item = new RadioMenuItem(name.substring(0, 1).toUpperCase(locale) + name.substring(1));
            item.setToggleGroup(group);
            item.setSelected(locale == (Locale.getDefault().getLanguage().equals("fr") ? Locale.FRENCH : Locale.ENGLISH));
            item.setOnAction(_ -> browser.setLanguage(locale));
            languageMenu.getItems().add(item);
        }
    }

    // applied live to every window (a theme is the user agent stylesheet, see AppTheme)
    private void initThemeMenu() {
        ToggleGroup group = new ToggleGroup();
        for (AppTheme theme : AppTheme.values()) {
            RadioMenuItem item = new RadioMenuItem(theme.displayName());
            item.setToggleGroup(group);
            item.setOnAction(_ -> theme.select());
            themeMenu.getItems().add(item);
        }
        // possibly picked in another window
        listenerManager.listen(AppTheme.currentProperty(), (_, _, _) -> selectCurrentTheme());
        selectCurrentTheme();
    }

    private void selectCurrentTheme() {
        if (AppTheme.current() != null) {
            ((RadioMenuItem) themeMenu.getItems().get(AppTheme.current().ordinal())).setSelected(true);
        }
    }

    private Computations computations() {
        return new Computations(sceneModel(), browser.networkJobs());
    }

    @FXML
    private void onLoadFlow() {
        computations().runLoadFlow();
    }

    @FXML
    private void onSecurityAnalysis() {
        computations().runSecurityAnalysis();
    }

    @FXML
    private void onSensitivityAnalysis() {
        computations().runSensitivityAnalysis();
    }

    @FXML
    private void onRao() {
        computations().runRao();
    }

    @FXML
    private void onNavigateBackward() {
        history().navigateBackward();
    }

    @FXML
    private void onNavigateForward() {
        history().navigateForward();
    }

    // skipLast: 1 for the past, whose last entry is the page shown
    private void showHistoryMenu(Button anchor, ContextMenuEvent event, ObservableList<Route> routes, int skipLast, IntConsumer navigateTo) {
        ContextMenu menu = new ContextMenu();
        for (int i = routes.size() - 1 - skipLast; i >= 0; i--) {
            int index = i;
            Route route = routes.get(i);
            Consumer<OpenTarget> open = target -> {
                if (target.kind() == OpenTarget.Kind.CURRENT_TAB) {
                    navigateTo.accept(index);
                } else {
                    open(route, target);
                }
            };
            menu.getItems().add(Links.menuItem(FullRowMenuItems.create(mainModel.getRoutes().historyLabel(route, sceneModel().getNetwork()), null), menu::hide, open));
        }
        if (!menu.getItems().isEmpty()) {
            menu.show(anchor, event.getScreenX(), event.getScreenY());
        }
    }

    @FXML
    private void onNotifications() {
        mainModel.getNotificationsModel().setPanelOpen(notificationsButton.isSelected());
        window.setNotificationsPanel(notificationsButton.isSelected() ? notificationsView : null);
    }

    @FXML
    private void onSaveStudy() {
        StudyCommands.save(window.stage(), sceneModel());
    }

    @FXML
    private void onLoadStudy() {
        StudyCommands.load(window.stage(), sceneModel());
    }

    @FXML
    private void onExit() {
        browser.exit();
    }

    @FXML
    private void onUserGuidePdf() {
        userGuide.pdf().ifPresent(WindowToolBarController::openWithSystem);
    }

    @FXML
    private void onUserGuideHtml() {
        userGuide.html().ifPresent(WindowToolBarController::openWithSystem);
    }

    private static void openWithSystem(Path file) {
        try {
            Desktop.getDesktop().open(file.toFile());
        } catch (IOException e) {
            LOGGER.warn("Could not open {}", file, e);
        }
    }

    /**
     * The application's menu, shown by the window left of its tabs.
     */
    Node menu() {
        return menuButton;
    }

    @Override
    public void dispose() {
        super.dispose();
        notificationsController.dispose();
    }
}
