/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkChanges;
import com.powsybl.powsybldesktop.core.ObjectRenaming;
import com.powsybl.powsybldesktop.core.Routes;
import com.powsybl.powsybldesktop.navigation.ContainerTab;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.ui.parameters.ParametersController;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.testutil.SubnetworksTestFactory;
import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import com.powsybl.powsybldesktop.utils.Await;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.paint.Color;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class BrowserTest extends AbstractHeadlessApplicationTest {

    private static final Point2D OUTSIDE = new Point2D(5000, 5000);
    private static final Point2D OVER_FIRST = new Point2D(200, 300);
    // Command on macOS, Ctrl elsewhere
    private static final KeyCode SHORTCUT_KEY = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.T, false, true, false, false).isShortcutDown()
            ? KeyCode.CONTROL : KeyCode.COMMAND;
    private static final PseudoClass HOVER = PseudoClass.getPseudoClass("hover");
    private static final String CLOSE_BUTTON = "#tabLine .tab .close-button";
    // of a color component, for a background to be seen changing
    private static final double MIN_HOVER_CHANGE = 0.04;

    private final Network network = EurostagTutorialExample1Factory.create();
    private final Locale locale = Locale.getDefault();

    private MainModel mainModel;
    private Routes routes;
    private Browser browser;

    @Override
    public void start(Stage stage) {
        mainModel = new MainModel();
        routes = mainModel.getRoutes();
        browser = new Browser(mainModel);
        browser.start(stage);
        mainModel.addNetwork(network);
    }

    @AfterEach
    void tearDown() {
        Await.untilOnFx(() -> !mainModel.isBusy(network));
        interact(browser::dispose);
        Locale.setDefault(locale);
    }

    // for a second window not to cover the first, on the 1000 x 1000 headless screen
    private void shrinkWindow() {
        interact(() -> {
            window().stage().setWidth(480);
            window().stage().setHeight(480);
        });
    }

    // the headless robot's mouse events don't tell the keys held
    private void clickHolding(KeyCode key, String query) {
        Node node = lookup(query).query();
        interact(() -> List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED).forEach(type ->
                node.fireEvent(new MouseEvent(type, 1, 1, 1, 1, MouseButton.PRIMARY, 1, key == KeyCode.SHIFT, key == KeyCode.CONTROL, false, key == KeyCode.COMMAND,
                        type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true, null))));
    }

    private BrowserWindow window() {
        return browser.activeWindow();
    }

    private void open(Route route, OpenTarget target) {
        interact(() -> browser.activeTab().sceneModel().open(route, target));
    }

    private Page shownPage() {
        return browser.activeTab().page().page();
    }

    private List<Page> pages(BrowserWindow window) {
        return window.tabs().stream().map(tab -> routes.pageOf(tab.sceneModel().getHistory().getCurrent())).toList();
    }

    @Test
    void startsOnTheNetworksPageAndClicksNavigateInTheTab() {
        assertEquals(Page.NETWORKS, shownPage());

        clickOn("#mapButton");

        assertEquals(Page.MAP, shownPage());
        assertEquals(1, window().tabs().size());

        clickOn("#backwardButton");
        assertEquals(Page.NETWORKS, shownPage());
    }

    @Test
    void ctrlOrMiddleClickOpensABackgroundTabNextToTheCurrentOne() {
        BrowserTab first = browser.activeTab();

        clickHolding(SHORTCUT_KEY, "#mapButton");
        clickOn("#substationsButton", MouseButton.MIDDLE);

        assertSame(first, browser.activeTab());
        assertEquals(List.of(Page.NETWORKS, Page.SUBSTATIONS, Page.MAP), pages(window()));
        // only loaded once selected
        assertNull(window().tabs().get(1).page());
        interact(() -> window().select(window().tabs().get(1)));
        assertEquals(Page.SUBSTATIONS, shownPage());
    }

    @Test
    void theTitleBarButtonsFollowTheThemeAndNotTheSystem() {
        try {
            for (AppTheme theme : List.of(AppTheme.PRIMER_DARK, AppTheme.PRIMER_LIGHT)) {
                interact(theme::apply);
                for (ColorScheme scheme : ColorScheme.values()) {
                    interact(() -> window().stage().getScene().getPreferences().setColorScheme(scheme));
                    assertEquals(theme.isDark() ? ColorScheme.DARK : ColorScheme.LIGHT, HeaderBar.getSystemColorScheme(window().stage()));
                }
            }
        } finally {
            interact(AppTheme.DEFAULT::apply);
        }
    }

    @Test
    void hoveringHighlightsTabsAndToolBarButtonsInEveryTheme() {
        interact(() -> browser.newTab(window()));
        interact(() -> window().select(window().tabs().getFirst()));
        List<String> unseen = new ArrayList<>();
        try {
            for (AppTheme theme : AppTheme.values()) {
                interact(theme::apply);
                interact(() -> unseen.addAll(unseenHovers(theme)));
            }
        } finally {
            interact(AppTheme.DEFAULT::apply);
        }
        assertEquals(List.of(), unseen);
    }

    @Test
    void wholeToolBarFitsTheDefaultWindow() {
        for (Locale language : List.of(Locale.ENGLISH, Locale.FRENCH)) {
            interact(() -> browser.setLanguage(language));
            for (String query : List.of("#networksButton", "#tablesButton", "#inputsButton", "#resultsButton", "#diagnosticsButton",
                    "#parametersButton", "#notificationsButton")) {
                Node button = lookup(query).query();
                Bounds bounds = button.localToScene(button.getLayoutBounds());
                assertTrue(bounds.getWidth() > 0 && bounds.getMaxX() <= button.getScene().getWidth(), language + " " + query);
            }
        }
    }

    @Test
    void parametersMenuOpensTheTabChosen() {
        List<String> titles = ParametersController.tabTitles();
        int index = titles.indexOf(Messages.get("desktop.common.loadFlow"));
        MenuButton button = lookup("#parametersButton").query();
        List<MenuItem> entries = button.getItems().stream().filter(item -> !(item instanceof SeparatorMenuItem)).toList();
        assertEquals(titles.size(), entries.size());

        interact(entries.get(index)::fire);

        assertEquals(Page.PARAMETERS, shownPage());
        TabPane tabs = lookup("#tabPane").query();
        assertEquals(titles.get(index), tabs.getSelectionModel().getSelectedItem().getText());
    }

    private List<String> unseenHovers(AppTheme theme) {
        List<String> unseen = new ArrayList<>();
        Map<String, Node> nodes = new LinkedHashMap<>();
        for (String query : List.of("#menuButton", "#newTabButton", "#tabLine .tab", CLOSE_BUTTON,
                "#networksButton", "#mapButton", "#inputsButton")) {
            nodes.put(query, lookup(query).queryAll().stream().filter(Node::isVisible).reduce((_, last) -> last).orElseThrow());
        }
        Node closeButton = nodes.get(CLOSE_BUTTON);
        Map<String, Color> before = backgroundsOf(nodes);
        nodes.values().stream().filter(node -> node != closeButton).forEach(node -> node.pseudoClassStateChanged(HOVER, true));
        Map<String, Color> after = backgroundsOf(nodes);
        // hovered with its tab
        before.put(CLOSE_BUTTON, after.get(CLOSE_BUTTON));
        closeButton.pseudoClassStateChanged(HOVER, true);
        after.put(CLOSE_BUTTON, backgroundsOf(nodes).get(CLOSE_BUTTON));
        after.forEach((query, hovered) -> {
            double change = distance(before.get(query), hovered);
            if (change < MIN_HOVER_CHANGE) {
                unseen.add("%s %s %.3f".formatted(theme, query, change));
            }
        });
        nodes.values().forEach(node -> node.pseudoClassStateChanged(HOVER, false));
        return unseen;
    }

    // beside their left edge, where there is neither text nor icon
    private static Map<String, Color> backgroundsOf(Map<String, Node> nodes) {
        PixelReader pixels = nodes.values().iterator().next().getScene().snapshot(null).getPixelReader();
        Map<String, Color> backgrounds = new LinkedHashMap<>();
        nodes.forEach((query, node) -> {
            Bounds bounds = node.localToScene(node.getLayoutBounds());
            backgrounds.put(query, pixels.getColor((int) bounds.getMinX() + 3, (int) bounds.getCenterY()));
        });
        return backgrounds;
    }

    private static double distance(Color a, Color b) {
        return Math.max(Math.abs(a.getRed() - b.getRed()), Math.max(Math.abs(a.getGreen() - b.getGreen()), Math.abs(a.getBlue() - b.getBlue())));
    }

    @Test
    void shiftClickOpensANewWindow() {
        clickHolding(KeyCode.SHIFT, "#mapButton");

        assertEquals(2, browser.windows().size());
        assertTrue(browser.windows().stream().anyMatch(window -> pages(window).equals(List.of(Page.MAP))));
        assertTrue(browser.windows().stream().anyMatch(window -> pages(window).equals(List.of(Page.NETWORKS))));
    }

    @Test
    void aLinkDroppedOutsideAnyWindowOpensANewOneAndOverAWindowANewTab() {
        shrinkWindow();
        open(routes.page(Page.LOGS), OpenTarget.dropAt(OUTSIDE.getX(), OUTSIDE.getY()));
        assertEquals(2, browser.windows().size());

        BrowserWindow first = browser.windows().stream().filter(window -> pages(window).equals(List.of(Page.NETWORKS))).findFirst().orElseThrow();
        interact(() -> first.selectedTab().sceneModel().open(routes.page(Page.REPORTS), OpenTarget.dropAt(OVER_FIRST.getX(), OVER_FIRST.getY())));
        assertEquals(List.of(Page.NETWORKS, Page.REPORTS), pages(first));
    }

    @Test
    void aTabKeepsItsHistoryAndPageWhenMovedToANewWindowAndBack() {
        shrinkWindow();
        BrowserWindow first = window();
        open(routes.page(Page.LOGS), OpenTarget.BACKGROUND_TAB);
        BrowserTab moved = first.tabs().get(1);
        interact(() -> first.select(moved));
        Pages.LoadedPage page = moved.page();

        interact(() -> browser.move(moved, OUTSIDE));
        assertEquals(2, browser.windows().size());
        assertEquals(List.of(Page.NETWORKS), pages(first));
        assertSame(page, moved.page());

        // the window left empty closes
        interact(() -> browser.move(moved, OVER_FIRST));
        assertEquals(List.of(first), browser.windows());
        assertEquals(List.of(Page.NETWORKS, Page.LOGS), pages(first));
        assertSame(moved, first.selectedTab());
        assertSame(page, moved.page());
    }

    @Test
    void draggingATabReordersIt() {
        open(routes.page(Page.LOGS), OpenTarget.BACKGROUND_TAB);
        open(routes.page(Page.REPORTS), OpenTarget.BACKGROUND_TAB);
        assertEquals(List.of(Page.NETWORKS, Page.REPORTS, Page.LOGS), pages(window()));

        drag(".tab-line .tab:selected").moveBy(600, 0).drop();

        assertEquals(List.of(Page.REPORTS, Page.LOGS, Page.NETWORKS), pages(window()));
        assertEquals(Page.NETWORKS, shownPage());
    }

    // the title bar where the platform has the tabs in it, unlike the headless one
    @Test
    void theWindowIsMovedFromBesideTheTabsHoweverManyThereAre() {
        BrowserWindow window = browser.windows().getFirst();
        for (int i = 0; i < 3; i++) {
            Node newTab = lookup("#newTabButton").query();
            Node bar = newTab.getParent();
            double barEnd = bar.localToScene(bar.getLayoutBounds()).getMaxX();
            assertEquals(HeaderDragType.DRAGGABLE, HeaderBar.getDragType(bar));
            assertTrue(newTab.localToScene(newTab.getLayoutBounds()).getMaxX() <= barEnd - 40, "no room left");
            assertNull(HeaderBar.getDragType(lookup("#tabLine").query()));
            // the menu keeps its place, left of them
            Node menu = lookup("#menuButton").query();
            assertTrue(menu.localToScene(menu.getLayoutBounds()).getMinX() >= 0);
            assertTrue(menu.localToScene(menu.getLayoutBounds()).getMaxX() <= lookup("#tabLine").query().localToScene(0, 0).getX());
            assertTrue(menu.getLayoutBounds().getWidth() >= menu.prefWidth(-1));
            interact(() -> {
                for (int j = 0; j < 8; j++) {
                    browser.newTab(window);
                }
            });
        }
    }

    @Test
    void shortcutsOpenSwitchCloseAndReopenTabs() {
        clickOn("#mapButton");
        press(SHORTCUT_KEY, KeyCode.T).release(KeyCode.T, SHORTCUT_KEY);
        assertEquals(List.of(Page.MAP, Page.NETWORKS), pages(window()));
        assertEquals(Page.NETWORKS, shownPage());

        // Ctrl on macOS too
        press(KeyCode.CONTROL, KeyCode.TAB).release(KeyCode.TAB, KeyCode.CONTROL);
        assertEquals(Page.MAP, shownPage());

        press(SHORTCUT_KEY, KeyCode.W).release(KeyCode.W, SHORTCUT_KEY);
        assertEquals(List.of(Page.NETWORKS), pages(window()));

        press(SHORTCUT_KEY, KeyCode.SHIFT, KeyCode.T).release(KeyCode.T, KeyCode.SHIFT, SHORTCUT_KEY);
        assertEquals(Page.MAP, shownPage());
        press(KeyCode.ALT, KeyCode.LEFT).release(KeyCode.LEFT, KeyCode.ALT);
        assertEquals(Page.NETWORKS, shownPage());
    }

    @Test
    void closingATabFromItsButtonSelectsItsNeighbour() {
        open(routes.page(Page.LOGS), OpenTarget.BACKGROUND_TAB);

        clickOn(".tab-line .tab:selected .close-button");

        assertEquals(List.of(Page.LOGS), pages(window()));
        assertEquals(Page.LOGS, shownPage());
    }

    @Test
    void theToolbarFollowsTheSelectedTab() {
        clickOn("#mapButton");
        open(routes.page(Page.LOGS), OpenTarget.BACKGROUND_TAB);
        assertTrue(!lookup("#backwardButton").query().isDisabled());

        interact(() -> window().select(window().tabs().get(1)));

        assertTrue(lookup("#backwardButton").query().isDisabled());
        assertTrue(window().stage().getTitle().startsWith(routes.title(routes.page(Page.LOGS), false)), window().stage().getTitle());
    }

    @Test
    void tabsTellTheirNetworkOnlyWhenTheyShowSeveral() {
        Network other = EurostagTutorialExample1Factory.create();
        other.setName("other");
        interact(() -> mainModel.addNetwork(other));
        open(routes.page(Page.MAP, network), OpenTarget.CURRENT_TAB);
        open(routes.page(Page.NETWORK_TABLE_LOADS, network), OpenTarget.BACKGROUND_TAB);
        open(routes.page(Page.LOGS), OpenTarget.BACKGROUND_TAB);
        assertEquals(List.of("Map", "Logs", "Loads"), titles());

        open(routes.page(Page.MAP, other), OpenTarget.BACKGROUND_TAB);
        assertEquals(List.of("Map – sim1", "Map – other", "Logs", "Loads – sim1"), titles());

        interact(() -> browser.close(window().tabs().get(1)));
        assertEquals(List.of("Map", "Logs", "Loads"), titles());
    }

    private List<String> titles() {
        return window().tabs().stream().map(tab -> tab.header().getText()).toList();
    }

    @Test
    void anEquipmentsDetailsAreAPageOfTheHistory() {
        open(routes.object(Page.EQUIPMENT, network.getGenerator("GEN")), OpenTarget.CURRENT_TAB);
        Pages.LoadedPage generator = browser.activeTab().page();
        open(routes.object(Page.EQUIPMENT, network.getLoad("LOAD")), OpenTarget.CURRENT_TAB);
        assertNotSame(generator, browser.activeTab().page());

        clickOn("#backwardButton");

        assertSame(network.getGenerator("GEN"), browser.activeTab().page().object());
    }

    // its flow violations are a page as any other, gone with it
    @Test
    void anEquipmentsFlowViolationsAreAPage() {
        open(routes.flowViolations(network.getLine("NHV1_NHV2_1")), OpenTarget.CURRENT_TAB);
        assertEquals(Page.FLOW_VIOLATIONS, shownPage());

        interact(() -> browser.activeTab().sceneModel().getHistory().navigateBackward());
        assertEquals(Page.NETWORKS, shownPage());
    }

    @Test
    void removingTheEquipmentShownGoesBack() {
        open(routes.object(Page.EQUIPMENT, network.getLoad("LOAD")), OpenTarget.CURRENT_TAB);
        Await.untilOnFx(() -> !mainModel.isBusy(network));

        interact(() -> NetworkChanges.apply(mainModel, network, n -> n.getLoad("LOAD").remove()));

        assertEquals(Page.NETWORKS, shownPage());
    }

    // in the background too, and in the history of closed tabs
    @Test
    void closingANetworkForgetsItInEveryTab() {
        Network other = EurostagTutorialExample1Factory.create();
        interact(() -> mainModel.addNetwork(other));
        open(routes.page(Page.NETWORK_TABLE_LINES, other), OpenTarget.BACKGROUND_TAB);
        open(routes.object(Page.EQUIPMENT, other.getLoad("LOAD")), OpenTarget.BACKGROUND_TAB);
        BrowserWindow window = browser.windows().getFirst();
        interact(() -> browser.close(window.tabs().getLast()));
        Await.untilOnFx(() -> !mainModel.isBusy(other));

        interact(() -> mainModel.removeNetwork(other));

        for (BrowserTab tab : window.tabs()) {
            assertNotSame(other, tab.sceneModel().getNetwork());
            tab.sceneModel().getHistory().getPast().forEach(route -> assertNotSame(other, routes.networkOf(route)));
        }
        assertEquals(network, browser.activeTab().sceneModel().getNetwork());
        int tabs = window.tabs().size();
        interact(() -> browser.reopenClosedTab(window));
        window.tabs().stream().skip(tabs).forEach(tab -> assertNotSame(other, tab.sceneModel().getNetwork()));
    }

    // nothing is lost without asking, and only its own tab waits for the answer
    @Test
    void closingTheLastWindowAsksForConfirmationInItsTab() {
        BrowserWindow window = browser.windows().getFirst();
        interact(() -> browser.close(window));
        interact(() -> browser.close(window));
        assertEquals(1, lookup(".tab-dialog").queryAll().size());

        interact(() -> browser.newTab(window));
        assertEquals(0, lookup(".tab-dialog").queryAll().size());
        interact(() -> browser.close(window.tabs().getLast()));
        assertEquals(1, lookup(".tab-dialog").queryAll().size());
        WaitForAsyncUtils.waitForFxEvents();
        type(KeyCode.ESCAPE);

        assertEquals(0, lookup(".tab-dialog").queryAll().size());
        assertEquals(List.of(window), browser.windows());
    }

    @Test
    void anotherLanguageReloadsEveryTabWhereItIs() {
        open(routes.container(network.getVoltageLevel("VLGEN"), ContainerTab.GENERATORS), OpenTarget.CURRENT_TAB);
        Pages.LoadedPage page = browser.activeTab().page();

        interact(() -> {
            Locale.setDefault(Locale.FRENCH);
            browser.windows().forEach(BrowserWindow::reload);
        });

        assertNotSame(page, browser.activeTab().page());
        assertEquals(1, lookup("#menuButton").queryAll().size());
        assertEquals(Page.SUBSTATIONS, shownPage());
        clickOn("#backwardButton");
        assertEquals(Page.NETWORKS, shownPage());
    }

    @Test
    void eachTabsNetworkIsIndexedForSearch() {
        Network other = EurostagTutorialExample1Factory.create();
        interact(() -> mainModel.addNetwork(other));
        open(routes.page(Page.SUBSTATIONS, other), OpenTarget.BACKGROUND_TAB);

        Await.untilOnFx(() -> mainModel.getStudy(network).getSearchIndex(network) != null
                && mainModel.getStudy(other).getSearchIndex(other) != null);
        interact(() -> assertNotNull(mainModel.getStudy(other).getSearchIndex(other)));
    }

    // a row selected isn't an entry of its own, a page's tab is
    @Test
    void backReturnsToTheRowAndTheInnerTabLeft() {
        open(routes.page(Page.NETWORK_TABLE_LINES, network), OpenTarget.CURRENT_TAB);
        int entries = browser.activeTab().sceneModel().getHistory().getPast().size();
        TableView<?> table = from(browser.activeTab().content()).lookup(".table-view").query();
        interact(() -> table.getSelectionModel().select(1));
        assertEquals(entries, browser.activeTab().sceneModel().getHistory().getPast().size());
        Object line = table.getItems().get(1);

        open(routes.object(Page.EQUIPMENT, network.getLine("NHV1_NHV2_1")), OpenTarget.CURRENT_TAB);
        interact(() -> innerTabs().getSelectionModel().select(1));
        open(routes.page(Page.LOGS), OpenTarget.CURRENT_TAB);

        clickOn("#backwardButton");
        assertEquals(Page.EQUIPMENT, shownPage());
        assertEquals(1, innerTabs().getSelectionModel().getSelectedIndex());
        clickOn("#backwardButton");
        assertEquals(0, innerTabs().getSelectionModel().getSelectedIndex());
        clickOn("#backwardButton");
        assertEquals(Page.NETWORK_TABLE_LINES, shownPage());
        TableView<?> restored = from(browser.activeTab().content()).lookup(".table-view").query();
        assertSame(line, restored.getSelectionModel().getSelectedItem());
    }

    private TabPane innerTabs() {
        return from(browser.activeTab().content()).lookup(".tab-pane").query();
    }

    @Test
    void theSubstationsTreeIsHiddenWhenOpenedOnAContainerUntilShown() {
        open(routes.container(network.getVoltageLevel("VLGEN")), OpenTarget.CURRENT_TAB);
        assertTrue(from(browser.activeTab().content()).lookup(".tree-view").queryAll().isEmpty());

        clickOn("#treeButton");
        assertEquals(1, from(browser.activeTab().content()).lookup(".tree-view").queryAll().size());

        open(routes.page(Page.LOGS), OpenTarget.CURRENT_TAB);
        clickOn("#backwardButton");
        assertEquals(1, from(browser.activeTab().content()).lookup(".tree-view").queryAll().size());
    }

    // through the page's scripts, as a mouse click on the generator's symbol
    @Test
    void middleClickInADiagramOpensABackgroundTab() throws Exception {
        open(routes.container(network.getVoltageLevel("VLGEN")), OpenTarget.CURRENT_TAB);
        String place = "(function () { var node = document.querySelector('.sld-generator path, .sld-generator circle');"
                + " if (!node) { return null; } var box = node.getBoundingClientRect();"
                + " return (box.left + box.width / 2) + ';' + (box.top + box.height / 2); })()";
        // the area diagram, in the other inner tab, has a web view too
        Supplier<Optional<WebView>> singleLineDiagram = () -> from(browser.activeTab().content()).lookup(".web-view").queryAllAs(WebView.class).stream()
                .filter(view -> view.getEngine().executeScript(place) instanceof String).findFirst();
        Await.untilOnFx(() -> singleLineDiagram.get().isPresent());

        interact(() -> {
            WebView webView = singleLineDiagram.get().orElseThrow();
            String[] center = ((String) webView.getEngine().executeScript(place)).split(";");
            // the event's coordinates are the scene's
            Point2D point = webView.localToScene(Double.parseDouble(center[0]) * webView.getZoom(), Double.parseDouble(center[1]) * webView.getZoom());
            webView.fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, point.getX(), point.getY(), point.getX(), point.getY(), MouseButton.MIDDLE, 1, false, false, false, false,
                    false, false, false, false, false, true, null));
        });

        assertEquals(List.of(Page.SUBSTATIONS, Page.EQUIPMENT), pages(window()));
        assertEquals(Page.SUBSTATIONS, shownPage());
    }

    // the row the table shown selects is its own, not the one left's
    @Test
    void backReturnsToTheRowOfATableLeftForARowOfAnother() {
        open(routes.table(Page.NETWORK_TABLE_LINES, network.getLine("NHV1_NHV2_2")), OpenTarget.CURRENT_TAB);
        open(routes.table(Page.NETWORK_TABLE_GENERATORS, network.getGenerator("GEN")), OpenTarget.CURRENT_TAB);

        clickOn("#backwardButton");

        assertEquals(Page.NETWORK_TABLE_LINES, shownPage());
        TableView<?> table = from(browser.activeTab().content()).lookup(".table-view").query();
        assertSame(network.getLine("NHV1_NHV2_2"), table.getSelectionModel().getSelectedItem());
        interact(() -> browser.activeTab().sceneModel().getHistory().navigateBackward());
        assertEquals(routes.page(Page.NETWORKS), Route.of(browser.activeTab().sceneModel().getHistory().getCurrent().path().getLast()));
        assertNull(browser.activeTab().sceneModel().getHistory().getCurrent().param("selected"));
    }

    @Test
    void aBackgroundTabFollowsItsEquipmentRenamedBeforeItIsShown() {
        open(routes.object(Page.EQUIPMENT, network.getLoad("LOAD")), OpenTarget.BACKGROUND_TAB);
        Await.untilOnFx(() -> !mainModel.isBusy(network));
        interact(() -> {
            network.getLoad("LOAD").setId("L2");
            mainModel.setObjectRenamed(new ObjectRenaming(network, "LOAD", "L2"));
        });

        interact(() -> window().select(window().tabs().getLast()));

        assertSame(network.getLoad("L2"), browser.activeTab().page().object());
    }

    // its view would read the removed equipment at each update
    @Test
    void aBackgroundTabNoLongerHoldsTheRemovedEquipmentItShowed() {
        open(routes.object(Page.EQUIPMENT, network.getLoad("LOAD")), OpenTarget.CURRENT_TAB);
        BrowserTab tab = browser.activeTab();
        interact(() -> browser.newTab(window()));
        Await.untilOnFx(() -> !mainModel.isBusy(network));

        interact(() -> NetworkChanges.apply(mainModel, network, n -> n.getLoad("LOAD").remove()));

        assertNull(tab.page());
        assertEquals(List.of(), mainModel.getNotificationsModel().getNotifications());
        interact(() -> window().select(tab));
        assertEquals(Page.NETWORKS, shownPage());
    }

    @Test
    void exitingAgainShowsTheTabAskingForConfirmation() {
        BrowserTab asking = browser.activeTab();
        interact(browser::exit);
        interact(() -> browser.newTab(window()));

        interact(browser::exit);

        assertSame(asking, browser.activeTab());
        assertEquals(1, lookup(".tab-dialog").queryAll().size());
    }

    // whatever is done meanwhile would be lost, and the study being written too by exiting
    @Test
    void everyWindowWaitsForAStudySavedOrLoaded() {
        interact(() -> mainModel.setStudyInProgress(true));

        clickOn("#mapButton");
        press(SHORTCUT_KEY, KeyCode.T).release(KeyCode.T, SHORTCUT_KEY);
        interact(() -> browser.close(window()));
        assertEquals(List.of(Page.NETWORKS), pages(window()));
        assertEquals(0, lookup(".tab-dialog").queryAll().size());

        interact(() -> mainModel.setStudyInProgress(false));
        clickOn("#mapButton");
        assertEquals(Page.MAP, shownPage());
    }

    @Test
    void aTabStillShowingANetworkWhoseSubnetworkIsDetachedStaysSearchable() {
        Network root = SubnetworksTestFactory.create();
        interact(() -> mainModel.addNetwork(root));
        open(routes.page(Page.SUBSTATIONS, root), OpenTarget.CURRENT_TAB);
        Await.untilOnFx(() -> !mainModel.isBusy(root) && mainModel.getStudy(root).getSearchIndex(root) != null);

        interact(() -> mainModel.detachSubnetworks(List.of(root.getSubnetwork(SubnetworksTestFactory.BUS_BREAKER))));

        assertSame(root, browser.activeTab().sceneModel().getNetwork());
        Await.untilOnFx(() -> mainModel.getStudy(root).getSearchIndex(root) != null);
    }

    // on macOS, the key of Back and Forward moves by word in a text
    @Test
    void altArrowsAreTheTextFieldsWhenFocused() {
        KeyEvent altLeft = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.LEFT, false, false, true, false);
        KeyEvent altUp = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, true, false);
        interact(() -> {
            ComboBox<String> editable = new ComboBox<>();
            editable.setEditable(true);
            assertTrue(BrowserWindow.movesByWord(altLeft, new TextField()));
            assertTrue(BrowserWindow.movesByWord(altLeft, editable));
            assertFalse(BrowserWindow.movesByWord(altLeft, new ComboBox<>()));
            assertFalse(BrowserWindow.movesByWord(altLeft, null));
            assertFalse(BrowserWindow.movesByWord(altUp, new TextField()));
        });
    }
}
