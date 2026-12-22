/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.core.joran.spi.JoranException;
import com.powsybl.cgmes.conformity.CgmesConformity1Catalog;
import com.powsybl.contingency.violations.LimitViolation;
import com.powsybl.contingency.violations.LimitViolationType;
import com.powsybl.iidm.network.Generator;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Line;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.ThreeSides;
import com.powsybl.iidm.network.TwoSides;
import com.powsybl.iidm.network.TwoWindingsTransformer;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.iidm.network.extensions.Coordinate;
import com.powsybl.iidm.network.extensions.SubstationPosition;
import com.powsybl.iidm.network.test.BatteryNetworkFactory;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.iidm.network.test.FourSubstationsNodeBreakerFactory;
import com.powsybl.iidm.network.test.TwoVoltageLevelNetworkFactory;
import com.powsybl.iidm.serde.test.MetrixTutorialSixBusesFactory;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.navigation.ContainerTab;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.parameters.GuiParameters;
import com.powsybl.powsybldesktop.parameters.MapViolationLayer;
import com.powsybl.powsybldesktop.sensitivity.SensitivityResultRows;
import com.powsybl.powsybldesktop.ui.form.TableColumnSupport;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import com.powsybl.powsybldesktop.violations.FlowViolation;
import com.powsybl.powsybldesktop.violations.Loading;
import com.powsybl.powsybldesktop.violations.VoltageRange;
import com.powsybl.powsybldesktop.violations.VoltageViolation;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.web.WebView;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.testfx.robot.Motion;
import org.testfx.util.NodeQueryUtils;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Not a regression test: walks through the user's guide quick start tutorials, then through the
 * views, and writes the screenshots the guide shows: of a window or of a single control.
 * Excluded from the default build, run with {@code mvn test -Pug-screenshots}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
@Tag("user-guide")
class UserGuideScreenshotsTest extends AbstractHeadlessApplicationTest {

    private static final int FLOWS_CLOSE_UP_ZOOM = 12;
    private static final int FLOWS_CLOSE_UP_WIDTH = 520;
    private static final int FLOWS_CLOSE_UP_HEIGHT = 340;
    private static final int TABLE_MAX_HEIGHT = 560;
    private static final int TABLE_MIN_WIDTH = 720;
    private static final int TABLE_MARGIN = 8;
    private static final int DETAIL_WIDTH = 900;
    private static final int DETAIL_MIN_HEIGHT = 620;
    private static final Path OUTPUT_DIRECTORY = Path.of(System.getProperty("ug.screenshots.dir", "docs/ug/_generated/images"));

    private static final int WIDTH = 1680;
    private static final int HEIGHT = 1050;

    private MainModel mainModel;
    private Browser browser;
    private Stage stage;
    private Region root;
    private final List<String> writtenScreenshots = new ArrayList<>();

    // the logs screenshot shows what the application logs, which logback-test.xml mostly turns off for the other tests
    @BeforeAll
    static void logAsTheApplication() throws JoranException {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.reset();
        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(UserGuideScreenshotsTest.class.getResource("/logback.xml"));
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        mainModel = new MainModel();
        browser = new Browser(mainModel);
        browser.start(stage);

        // The headless screen is 1000 x 1000 and keeps popups within it: the window must fit in it, at its origin, for
        // menus to open under their button as on a real screen. So the window shows the top left part of a larger one,
        // laid out at its preferred size by the Pane, and the screenshots are taken from that one.
        Scene scene = stage.getScene();
        root = (Region) scene.getRoot();
        scene.setRoot(new Pane());
        root.setPrefSize(WIDTH, HEIGHT);
        ((Pane) scene.getRoot()).getChildren().add(root);
        stage.setWidth(1000);
        stage.setHeight(720);
        stage.setX(0);
        stage.setY(0);
    }

    @AfterEach
    void tearDown() {
        interact(browser::dispose);
    }

    @Test
    void quickStartTutorials() throws TimeoutException, IOException {
        Files.createDirectories(OUTPUT_DIRECTORY);
        Network network = loadSmallGrid();
        runLoadFlow(network);
        runSecurityAnalysis(network);
        runSensitivityAnalysis(network);
        runRao(network);
        views(network);
        assertEquals(List.of("quickstart-start", "quickstart-sample-menu", "quickstart-network-loaded", "quickstart-network-map",
                "quickstart-loadflow-run", "quickstart-loadflow-results", "quickstart-loadflow-components", "quickstart-loadflow-sld",
                "quickstart-loadflow-violations", "quickstart-loadflow-map",
                "map-flows-close-up", "quickstart-sa-add-contingencies", "quickstart-sa-contingencies",
                "quickstart-sa-done", "general-notifications", "quickstart-sa-results", "quickstart-sa-flows-by-contingency",
                "quickstart-sa-map", "quickstart-sa-map-no-contingency-voltage", "map-violations-box", "map-voltage-ranges-box",
                "map-show-flows-box", "quickstart-sensi-add-matrix", "quickstart-sensi-pick-line", "quickstart-sensi-pick-generators",
                "quickstart-sensi-matrix", "quickstart-sensi-results", "quickstart-sensi-results-contingency",
                "quickstart-rao-new-crac", "quickstart-rao-add-menu", "quickstart-rao-pick-lines", "quickstart-rao-cnec-states", "quickstart-rao-cnecs",
                "quickstart-rao-usage-rule", "quickstart-rao-range-action", "quickstart-rao-results", "quickstart-rao-results-actions",
                "general-main-toolbar", "networks-import-menu", "substations-nad", "substations-lines-tab",
                "search-box-match", "search-box-approximate", "search-box-not-found", "tables-lines", "tables-column-groups", "violations-equipment",
                "details-generator", "details-line-limits", "general-tabs", "sa-results-voltages",
                "limit-scalings", "parameters-user-interface", "parameters-network-import", "parameters-network-export",
                "parameters-single-line-diagram", "parameters-network-area-diagram", "parameters-load-flow", "parameters-security-analysis",
                "parameters-sensitivity-analysis", "parameters-rao", "parameters-crac-creation", "parameters-crac-generator", "reports", "logs"), writtenScreenshots);
    }

    private Network loadSmallGrid() throws TimeoutException {
        screenshot("quickstart-start");

        clickOn("#importMenuButton");
        moveTo(shown(Messages.get("networks.toolbar.import.sampleNetworks")), Motion.HORIZONTAL_FIRST);
        String smallNodeBreaker = "smallNodeBreakerWithVoltageLimits (" + Messages.get("networks.toolbar.import.sampleNetworks.geographicalLayout") + ")";
        moveTo(shown(smallNodeBreaker), Motion.HORIZONTAL_FIRST);
        screenshot("quickstart-sample-menu");
        clickOn(shown(smallNodeBreaker), Motion.HORIZONTAL_FIRST);

        waitUntil(() -> sceneModel().getNetwork() != null && !mainModel.isBusy(sceneModel().getNetwork()));
        screenshot("quickstart-network-loaded");

        openMap();
        screenshot("quickstart-network-map");
        return sceneModel().getNetwork();
    }

    private void runLoadFlow(Network network) throws TimeoutException {
        clickOn(shown(Messages.get("main.toolbar.run")), Motion.HORIZONTAL_FIRST);
        moveTo(shown(Messages.get("desktop.common.loadFlow")), Motion.HORIZONTAL_FIRST);
        screenshot("quickstart-loadflow-run");
        clickOn(shown(Messages.get("desktop.common.loadFlow")), Motion.HORIZONTAL_FIRST);
        waitUntil(() -> mainModel.getStudy(network).getLoadFlowResult() != null && !mainModel.isBusy(network));
        screenshot("quickstart-loadflow-results");
        interact(() -> mainModel.getNotificationsModel().clear());

        openResults("main.toolbar.loadflowresult");
        screenshot("quickstart-loadflow-components");

        VoltageLevel voltageLevel = network.getVoltageLevelStream()
                .max(Comparator.comparingInt(VoltageLevel::getConnectableCount))
                .orElseThrow();
        interact(() -> sceneModel().navigate(mainModel.getRoutes().container(voltageLevel, ContainerTab.SINGLE_LINE)));
        waitForWebViews();
        Node fitToScreen = lookup("#fitToScreenToggleButton").match(NodeQueryUtils.isVisible()).query();
        clickOn(fitToScreen);
        waitForWebViews();
        screenshot("quickstart-loadflow-sld");

        openResults("main.toolbar.violations");
        screenshot("quickstart-loadflow-violations");

        openMap();
        screenshot("quickstart-loadflow-map");
        flowsCloseUp(network);
    }

    /**
     * Zoomed in on the substation with the most lines, where their flow chevrons show, then back to the view before,
     * which the map remembers for the next screenshots.
     */
    private void flowsCloseUp(Network network) {
        Substation busiest = network.getSubstationStream()
                .filter(substation -> substation.getExtension(SubstationPosition.class) != null)
                .max(Comparator.comparingLong(substation -> network.getLineStream()
                        .filter(line -> line.getTerminal1().getVoltageLevel().getSubstation().orElse(null) == substation
                                || line.getTerminal2().getVoltageLevel().getSubstation().orElse(null) == substation)
                        .count()))
                .orElseThrow();
        Coordinate coordinate = busiest.getExtension(SubstationPosition.class).getCoordinate();
        WebView webView = lookup((Node node) -> node instanceof WebView && node.isVisible()).query();
        String[] view = new String[1];
        interact(() -> {
            view[0] = (String) webView.getEngine().executeScript("JSON.stringify([map.getCenter(), map.getZoom()])");
            webView.getEngine().executeScript("map.setView([%s, %s], %d, {animate: false})"
                    .formatted(coordinate.getLatitude(), coordinate.getLongitude(), FLOWS_CLOSE_UP_ZOOM));
        });
        waitForWebViews();
        interact(() -> {
            Bounds bounds = webView.localToScene(webView.getLayoutBounds());
            int centerX = (int) bounds.getCenterX();
            int centerY = (int) bounds.getCenterY();
            write("map-flows-close-up", composite().getSubimage(centerX - FLOWS_CLOSE_UP_WIDTH / 2, centerY - FLOWS_CLOSE_UP_HEIGHT / 2,
                    FLOWS_CLOSE_UP_WIDTH, FLOWS_CLOSE_UP_HEIGHT));
            webView.getEngine().executeScript("var v = JSON.parse('%s'); map.setView(v[0], v[1], {animate: false})".formatted(view[0]));
        });
        waitForWebViews();
    }

    private void runSecurityAnalysis(Network network) throws TimeoutException {
        openInput("main.toolbar.contingencies");
        clickOn(shown(Messages.get("desktop.common.action.add")), Motion.HORIZONTAL_FIRST);
        moveTo(shown(Messages.get("contingencies.kind.lineCriterion")), Motion.HORIZONTAL_FIRST);
        screenshot("quickstart-sa-add-contingencies");
        clickOn(shown(Messages.get("contingencies.kind.lineCriterion")), Motion.HORIZONTAL_FIRST);
        // the instantiated contingencies are computed off the FX thread, the network busy meanwhile
        waitUntil(() -> !mainModel.isBusy(network));
        screenshot("quickstart-sa-contingencies");

        clickOn(shown(Messages.get("main.toolbar.run")), Motion.HORIZONTAL_FIRST);
        clickOn(shown(Messages.get("desktop.common.securityAnalysis")), Motion.HORIZONTAL_FIRST);
        waitUntil(() -> mainModel.getStudy(network).getSecurityAnalysisResult() != null && !mainModel.isBusy(network));
        screenshot("quickstart-sa-done");
        interact(((ToggleButton) lookup("#notificationsButton").query())::fire);
        Node notificationsPanel = lookup("#notificationsListView").query().getParent().getParent();
        screenshotPart("general-notifications", notificationsPanel, Integer.MAX_VALUE, 140);
        interact(((ToggleButton) lookup("#notificationsButton").query())::fire);
        interact(() -> mainModel.getNotificationsModel().clear());

        openResults("main.toolbar.securityAnalysisResults");
        screenshot("quickstart-sa-results");

        // the tab title ends with its row count
        String flowsByContingency = Messages.get("securityAnalysisResults.tab.flowByContingency", "").replace("()", "");
        Node flowsByContingencyTab = lookup((Node node) -> node instanceof Labeled labeled && labeled.getText() != null
                && labeled.getText().startsWith(flowsByContingency)).query();
        clickOn(flowsByContingencyTab);
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("quickstart-sa-flows-by-contingency");

        openMap();
        screenshot("quickstart-sa-map");
        // the Violations box is outside the headless window, which only shows the main view's top left part
        CheckBox contingencyVoltage = (CheckBox) shown(MapViolationLayer.CONTINGENCY_VOLTAGE.getLabel());
        interact(() -> contingencyVoltage.setSelected(false));
        waitForWebViews();
        screenshot("quickstart-sa-map-no-contingency-voltage");
        interact(() -> contingencyVoltage.setSelected(true));
        waitForWebViews();
        screenshotNode("map-violations-box", lookup("#violationsBox").query());
        screenshotNode("map-voltage-ranges-box", lookup("#baseVoltagesBox").query());
        screenshotNode("map-show-flows-box", lookup("#showFlowsCheckBox").query().getParent());
    }

    private void runSensitivityAnalysis(Network network) throws TimeoutException {
        openInput("main.toolbar.sensitivityFactors");
        clickOn(shown(Messages.get("desktop.common.action.add")), Motion.HORIZONTAL_FIRST);
        moveTo(shown(Messages.get("sensitivityFactors.add.matrix")), Motion.HORIZONTAL_FIRST);
        screenshot("quickstart-sensi-add-matrix");
        clickOn(shown(Messages.get("sensitivityFactors.add.matrix")), Motion.HORIZONTAL_FIRST);
        WaitForAsyncUtils.waitForFxEvents();
        TextField nameField = lookup((Node node) -> node instanceof TextField && node.isVisible()).query();
        interact(() -> {
            nameField.setText("Line 8-30");
            nameField.getOnAction().handle(null);
        });

        // the functions' Add… button first, the variables' next
        List<Button> addButtons = lookup((Node node) -> node instanceof Button button && Messages.get("sensitivityFactors.add.elements").equals(button.getText()))
                .<Button>queryAll().stream().sorted(Comparator.comparingDouble(button -> button.localToScene(0, 0).getY())).toList();
        clickOn(addButtons.getFirst());
        pick(List.of("8-30"), "quickstart-sensi-pick-line");
        clickOn(addButtons.getLast());
        pick(List.of("Breed", "Sporn", "Glen Lyn", "ClinchRv"), "quickstart-sensi-pick-generators");
        screenshot("quickstart-sensi-matrix");

        clickOn(shown(Messages.get("main.toolbar.run")), Motion.HORIZONTAL_FIRST);
        clickOn(shown(Messages.get("desktop.common.sensitivityAnalysis")), Motion.HORIZONTAL_FIRST);
        waitUntil(() -> mainModel.getStudy(network).getSensitivityAnalysisResult() != null && !mainModel.isBusy(network));
        interact(() -> mainModel.getNotificationsModel().clear());

        openResults("main.toolbar.sensitivityAnalysisResults");
        screenshot("quickstart-sensi-results");
        // after the loss of line 26-30, of the line criterion list of the security analysis tutorial
        String line2630 = network.getLineStream().filter(line -> "26-30".equals(line.getNameOrId())).findFirst().orElseThrow().getId();
        ChoiceBox<SensitivityResultRows.State> states = lookup("#stateChoiceBox").query();
        interact(() -> states.setValue(states.getItems().stream().filter(state -> line2630.equals(state.state().contingencyId())).findFirst().orElseThrow()));
        screenshot("quickstart-sensi-results-contingency");
    }

    private void runRao(Network network) throws TimeoutException {
        openInput("main.toolbar.crac");
        clickOn("#newButton");
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("quickstart-rao-new-crac");
        closeDialog();

        // flow CNECs on the two overloaded lines, at the preventive state: the CRAC has no contingency yet
        clickOn("#addMenuButton");
        moveTo(shown(Messages.get("crac.add.flowCnecs")), Motion.HORIZONTAL_FIRST);
        screenshot("quickstart-rao-add-menu");
        clickOn(shown(Messages.get("crac.add.flowCnecs")), Motion.HORIZONTAL_FIRST);
        pick(List.of("8-9", "9-10"), "quickstart-rao-pick-lines");
        screenshot("quickstart-rao-cnec-states");
        closeDialog();
        interact(() -> mainModel.getNotificationsModel().clear());
        screenshot("quickstart-rao-cnecs");

        // a redispatching range action on Breed SM, then on Sporn SM, usable at the preventive instant
        addRedispatching("Breed", true);
        addRedispatching("Sporn", false);

        clickOn(shown(Messages.get("main.toolbar.run")), Motion.HORIZONTAL_FIRST);
        clickOn(shown(Messages.get("desktop.common.rao")), Motion.HORIZONTAL_FIRST);
        waitUntil(() -> mainModel.getStudy(network).getRaoResult() != null && !mainModel.isBusy(network));
        interact(() -> mainModel.getNotificationsModel().clear());

        openResults("main.toolbar.raoResults");
        screenshot("quickstart-rao-results");
        clickOn(shown(Messages.get("raoResults.tab.actions")));
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("quickstart-rao-results-actions");
    }

    private void addRedispatching(String generator, boolean screenshots) throws TimeoutException {
        clickOn("#addMenuButton");
        clickOn(shown(Messages.get("crac.add.injectionRangeAction")), Motion.HORIZONTAL_FIRST);
        pick(List.of(generator), null);
        // the form's Name field, under its Id field
        TextField nameField = lookup((Node node) -> node instanceof TextField && node.isVisible() && node.localToScene(0, 0).getX() > 600).<TextField>queryAll()
                .stream().sorted(Comparator.comparingDouble(field -> field.localToScene(0, 0).getY())).toList().get(1);
        interact(() -> {
            nameField.setText("Redispatching " + generator);
            nameField.getOnAction().handle(null);
        });
        Button addRule = lookup((Node node) -> node instanceof Button button && button.isVisible() && button.getTooltip() != null
                && Messages.get("crac.usageRules.add").equals(button.getTooltip().getText())).query();
        // below the visible part of the headless window
        interact(addRule::fire);
        if (screenshots) {
            screenshot("quickstart-rao-usage-rule");
        }
        closeDialog();
        if (screenshots) {
            screenshot("quickstart-rao-range-action");
        }
    }

    // the dialog shown, by its OK button
    private void closeDialog() {
        DialogPane dialogPane = lookup(".dialog-pane").query();
        interact(() -> ((Button) dialogPane.lookupButton(ButtonType.OK)).fire());
        WaitForAsyncUtils.waitForFxEvents();
    }

    // in the picker dialog: each search, then its first match checked, then the dialog closed; a screenshot unless no name
    private void pick(List<String> searches, String screenshotName) throws TimeoutException {
        WaitForAsyncUtils.waitForFxEvents();
        Node dialogPane = lookup(".dialog-pane").query();
        TextField search = from(dialogPane).lookup(".text-field").query();
        // disabled until the network's candidates are read, off the FX thread
        waitUntil(() -> !search.isDisabled());
        for (String text : searches) {
            interact(() -> search.setText(text));
            WaitForAsyncUtils.waitForFxEvents();
            // the list's, not the kind filter's
            clickOn(from(dialogPane).lookup(".list-cell .check-box").<CheckBox>query());
        }
        if (screenshotName != null) {
            screenshot(screenshotName);
        }
        interact(() -> ((Button) ((DialogPane) dialogPane).lookupButton(ButtonType.OK)).fire());
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void views(Network network) throws TimeoutException {
        screenshotNode("general-main-toolbar", root.lookup(".tool-bar"));

        interact(() -> show(Page.NETWORKS));
        clickOn("#importMenuButton");
        moveTo(shown(Messages.get("networks.toolbar.import.sampleNetworks")), Motion.HORIZONTAL_FIRST);
        screenshot("networks-import-menu");
        type(KeyCode.ESCAPE, 2);

        VoltageLevel voltageLevel = network.getVoltageLevelStream()
                .max(Comparator.comparingInt(VoltageLevel::getConnectableCount))
                .orElseThrow();
        navigateToContainer(voltageLevel, ContainerTab.AREA);
        Slider depth = lookup(".slider").match(NodeQueryUtils.isVisible()).query();
        interact(() -> depth.setValue(2));
        waitForWebViews();
        clickOn(lookup("#fitToScreenToggleButton").match(NodeQueryUtils.isVisible()).<Node>query());
        waitForWebViews();
        screenshot("substations-nad");
        navigateToContainer(voltageLevel, ContainerTab.LINES);
        screenshot("substations-lines-tab");
        searchScreenshots(voltageLevel);

        interact(() -> show(Page.NETWORK_TABLE_LINES));
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("tables-lines");
        Node solvedValues = lookup((Node node) -> node instanceof CheckBox checkBox && checkBox.isVisible()
                && Messages.get("desktop.common.columnGroup.solvedValues").equals(checkBox.getText())).query();
        screenshotPart("tables-column-groups", solvedValues.getParent(),
                (int) solvedValues.localToScene(solvedValues.getLayoutBounds()).getMaxX() + 8, 60);

        equipmentViolations();

        Line overloaded = network.getLine(mainModel.getStudy(network).getViolations().getFlowViolations().keySet().stream()
                .filter(id -> network.getLine(id) != null).sorted().findFirst().orElseThrow());
        Generator generator = network.getGeneratorStream()
                .max(Comparator.comparingDouble(Generator::getMaxP))
                .orElseThrow();
        interact(() -> show(Page.NETWORK_TABLE_GENERATORS));
        openDetails(generator);
        detailScreenshot("details-generator");
        interact(() -> show(Page.NETWORK_TABLE_LINES));
        openDetails(overloaded);
        selectTab(root, Messages.get("detail.tab.limits"));
        detailScreenshot("details-line-limits");
        selectTab(root, Messages.get("detail.tab.main"));
        interact(() -> {
            sceneModel().open(mainModel.getRoutes().page(Page.MAP, network), OpenTarget.BACKGROUND_TAB);
            sceneModel().open(mainModel.getRoutes().container(voltageLevel), OpenTarget.BACKGROUND_TAB);
        });
        screenshot("general-tabs");

        interact(() -> show(Page.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS));
        WaitForAsyncUtils.waitForFxEvents();
        selectTab(root, Messages.get("securityAnalysisResults.tab.voltage", "").replace("()", ""));
        screenshot("sa-results-voltages");

        limitScalings(network);

        interact(() -> show(Page.PARAMETERS));
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("parameters-user-interface");
        selectTab(root, Messages.get("parameters.tab.networkImport"));
        screenshot("parameters-network-import");
        selectTab(root, Messages.get("parameters.tab.networkExport"));
        screenshot("parameters-network-export");
        selectTab(root, Messages.get("desktop.common.singleLineDiagram"));
        screenshot("parameters-single-line-diagram");
        selectTab(root, Messages.get("desktop.common.networkAreaDiagram"));
        screenshot("parameters-network-area-diagram");
        selectTab(root, Messages.get("desktop.common.loadFlow"));
        screenshot("parameters-load-flow");
        selectTab(root, Messages.get("desktop.common.securityAnalysis"));
        screenshot("parameters-security-analysis");
        selectTab(root, Messages.get("desktop.common.sensitivityAnalysis"));
        screenshot("parameters-sensitivity-analysis");
        selectTab(root, Messages.get("desktop.common.rao"));
        screenshot("parameters-rao");
        selectTab(root, Messages.get("parameters.tab.cracCreation"));
        screenshot("parameters-crac-creation");
        selectTab(root, Messages.get("parameters.tab.cracGenerator"));
        screenshot("parameters-crac-generator");

        interact(() -> show(Page.REPORTS));
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("reports");

        interact(() -> show(Page.LOGS));
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("logs");
    }

    private void limitScalings(Network network) throws TimeoutException {
        interact(() -> show(Page.LIMIT_SCALINGS));
        clickOn("#addButton");
        TextField valueField = lookup("#valueField").query();
        interact(() -> {
            valueField.setText("90");
            valueField.getOnAction().handle(null);
        });
        waitUntil(() -> !mainModel.isBusy(network));
        screenshot("limit-scalings");
        interact(() -> mainModel.getStudy(network).getLimitScalings().clear());
        waitUntil(() -> !mainModel.isBusy(network));
    }

    private void navigateToContainer(VoltageLevel voltageLevel, ContainerTab tab) {
        interact(() -> sceneModel().navigate(mainModel.getRoutes().container(voltageLevel, tab)));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void searchScreenshots(VoltageLevel voltageLevel) throws TimeoutException {
        TextField field = lookup("#searchField").match(NodeQueryUtils.isVisible()).query();
        // the search box root: the field and its buttons, then the status line
        Node searchBox = field.getParent().getParent();
        waitUntil(() -> !field.isDisabled());
        String name = voltageLevel.getNameOrId();
        search(field, name.substring(0, 4));
        screenshotNode("search-box-match", searchBox);
        // a letter replaced: no exact match left, only approximate ones
        search(field, name.substring(0, 2) + "x" + name.substring(3));
        screenshotNode("search-box-approximate", searchBox);
        search(field, "zzqqxxww");
        screenshotNode("search-box-not-found", searchBox);
        search(field, "");
    }

    private void search(TextField field, String text) {
        interact(() -> field.setText(text));
        WaitForAsyncUtils.sleep(500, TimeUnit.MILLISECONDS);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void equipmentViolations() {
        interact(() -> show(Page.NETWORK_TABLE_VIOLATIONS));
        WaitForAsyncUtils.waitForFxEvents();
        Button info = (Button) lookup((Node node) -> node instanceof Button button && button.getTooltip() != null
                && Messages.get("violations.details").equals(button.getTooltip().getText()) && node.isVisible()).query();
        interact(info::fire);
        WaitForAsyncUtils.waitForFxEvents();
        screenshot("violations-equipment");
        interact(() -> sceneModel().getHistory().navigateBackward());
    }

    // Selects the equipment's row in the shown table, then clicks its info button
    private void openDetails(Identifiable<?> equipment) {
        WaitForAsyncUtils.waitForFxEvents();
        @SuppressWarnings("unchecked")
        TableView<Object> table = (TableView<Object>) lookup((Node node) -> node instanceof TableView<?> tableView
                && tableView.getItems().contains(equipment) && node.isVisible()).query();
        interact(() -> {
            table.getSelectionModel().select(equipment);
            table.scrollTo(equipment);
        });
        WaitForAsyncUtils.waitForFxEvents();
        TableRow<?> row = lookup((Node node) -> node instanceof TableRow<?> tableRow && tableRow.getItem() == equipment
                && tableRow.getTableView() == table).query();
        Button info = (Button) row.lookupAll(".icon-button").stream()
                .filter(node -> node instanceof Button button && button.getTooltip() != null
                        && Messages.get("detail.open.tooltip").equals(button.getTooltip().getText()))
                .findFirst().orElseThrow();
        interact(info::fire);
        WaitForAsyncUtils.sleep(1, TimeUnit.SECONDS);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private SceneModel sceneModel() {
        return browser.activeTab().sceneModel();
    }

    private void show(Page page) {
        sceneModel().navigate(mainModel.getRoutes().page(page, sceneModel().getNetwork()));
    }

    // the page in a narrower window, as high as needed to show it without scrolling
    private void detailScreenshot(String name) {
        Node page = browser.activeTab().content();
        layOut(DETAIL_WIDTH, HEIGHT);
        double[] hidden = new double[1];
        interact(() -> hidden[0] = page.lookupAll(".scroll-pane").stream()
                .map(ScrollPane.class::cast)
                .filter(scrollPane -> scrollPane.getContent() != null && isShown(scrollPane))
                .mapToDouble(scrollPane -> scrollPane.getContent().getLayoutBounds().getHeight() - scrollPane.getViewportBounds().getHeight())
                .max().orElse(-HEIGHT));
        double aroundPage = HEIGHT - page.getLayoutBounds().getHeight();
        layOut(DETAIL_WIDTH, Math.max(DETAIL_MIN_HEIGHT + aroundPage, Math.ceil(HEIGHT + hidden[0])));
        screenshotNode(name, page);
        layOut(WIDTH, HEIGHT);
    }

    // not in a tab that isn't selected
    private static boolean isShown(Node node) {
        return node == null || node.isVisible() && isShown(node.getParent());
    }

    private void layOut(double width, double height) {
        interact(() -> root.setPrefSize(width, height));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void selectTab(Node scope, String textStart) {
        interact(() -> {
            Tab tab = scope.lookupAll(".tab-pane").stream()
                    .map(TabPane.class::cast)
                    .flatMap(tabPane -> tabPane.getTabs().stream())
                    .filter(t -> t.getText() != null && t.getText().startsWith(textStart))
                    .findFirst().orElseThrow();
            tab.getTabPane().getSelectionModel().select(tab);
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * One screenshot per equipment table and per equipment detail view, each on the smallest sample network holding
     * that kind of equipment, with the detail view's own tabs where it has some.
     */
    @Test
    void equipment() throws TimeoutException, IOException {
        Files.createDirectories(OUTPUT_DIRECTORY);
        Network smallGrid = loadSample(UserGuideScreenshotsTest::smallGridWithOverloadManagementSystem);
        VoltageLevel voltageLevel = smallGrid.getVoltageLevelStream()
                .max(Comparator.comparingInt(VoltageLevel::getConnectableCount))
                .orElseThrow();
        tableScreenshot("table-substations", () -> show(Page.NETWORK_TABLE_SUBSTATIONS));
        detailScreenshots("detail-substation", voltageLevel.getSubstation().orElseThrow());
        tableScreenshot("table-voltage-levels", () -> show(Page.NETWORK_TABLE_VOLTAGE_LEVELS));
        detailScreenshots("detail-voltage-level", voltageLevel);
        tableScreenshot("table-busbar-sections", () -> show(Page.NETWORK_TABLE_BUSBAR_SECTIONS));
        detailScreenshots("detail-busbar-section", first(voltageLevel.getNodeBreakerView().getBusbarSectionStream()));
        tableScreenshot("table-buses-bus-branch-view", () -> show(Page.NETWORK_TABLE_BUSES_BUS_VIEW));
        tableScreenshot("table-buses-bus-breaker-view", () -> show(Page.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW));
        VoltageLevel switchesVoltageLevel = smallGrid.getVoltageLevelStream()
                .max(Comparator.comparingInt(vl -> vl.getNodeBreakerView().getSwitchCount()))
                .orElseThrow();
        tableScreenshot("table-switches", () -> sceneModel().navigate(mainModel.getRoutes().container(switchesVoltageLevel, ContainerTab.SWITCHES)));
        detailScreenshots("detail-switch", first(switchesVoltageLevel.getNodeBreakerView().getSwitchStream()));
        tableScreenshot("table-generators", () -> show(Page.NETWORK_TABLE_GENERATORS));
        detailScreenshots("detail-generator", smallGrid.getGeneratorStream().max(Comparator.comparingDouble(Generator::getMaxP)).orElseThrow(),
                "detail.tab.reactiveLimits");
        tableScreenshot("table-loads", () -> show(Page.NETWORK_TABLE_LOADS));
        detailScreenshots("detail-load", first(voltageLevel.getLoadStream()));
        tableScreenshot("table-lines", () -> show(Page.NETWORK_TABLE_LINES));
        detailScreenshots("detail-line", first(voltageLevel.getLineStream()));
        tableScreenshot("table-shunt-compensators", () -> show(Page.NETWORK_TABLE_SHUNT_COMPENSATORS));
        detailScreenshots("detail-shunt-compensator", first(smallGrid.getShuntCompensatorStream()), "detail.section.sections");
        tableScreenshot("table-overload-management-systems", () -> show(Page.NETWORK_TABLE_OVERLOAD_MANAGEMENT_SYSTEMS));
        detailScreenshots("detail-overload-management-system", first(smallGrid.getOverloadManagementSystemStream()), "edit.oms.trippings");

        Network microGrid = loadSample(() -> Network.read(CgmesConformity1Catalog.microGridBaseCaseAssembled().dataSource()));
        tableScreenshot("table-tie-lines", () -> show(Page.NETWORK_TABLE_TIE_LINES));
        detailScreenshots("detail-tie-line", first(microGrid.getTieLineStream()));
        tableScreenshot("table-boundary-lines", () -> show(Page.NETWORK_TABLE_BOUNDARY_LINES));
        detailScreenshots("detail-boundary-line", first(microGrid.getBoundaryLineStream()));
        tableScreenshot("table-transformers", () -> show(Page.NETWORK_TABLE_TRANSFORMERS));
        detailScreenshots("detail-two-winding-transformer", first(microGrid.getTwoWindingsTransformerStream()
                .filter(TwoWindingsTransformer::hasRatioTapChanger)), "transformers.column.ratioTapChanger");
        detailScreenshots("detail-three-winding-transformer", first(microGrid.getThreeWindingsTransformerStream()));

        Network metrix = loadSample(MetrixTutorialSixBusesFactory::create);
        tableScreenshot("table-hvdc-lines", () -> show(Page.NETWORK_TABLE_HVDC_LINES));
        detailScreenshots("detail-hvdc-line", first(metrix.getHvdcLineStream()));
        tableScreenshot("table-vsc-converter-stations", () -> show(Page.NETWORK_TABLE_VSC_CONVERTER_STATIONS));
        detailScreenshots("detail-vsc-converter-station", first(metrix.getVscConverterStationStream()));

        Network fourSubstations = loadSample(FourSubstationsNodeBreakerFactory::create);
        tableScreenshot("table-static-var-compensators", () -> show(Page.NETWORK_TABLE_STATIC_VAR_COMPENSATORS));
        detailScreenshots("detail-static-var-compensator", first(fourSubstations.getStaticVarCompensatorStream()));
        tableScreenshot("table-lcc-converter-stations", () -> show(Page.NETWORK_TABLE_LCC_CONVERTER_STATIONS));
        detailScreenshots("detail-lcc-converter-station", first(fourSubstations.getLccConverterStationStream()));

        Network batteries = loadSample(BatteryNetworkFactory::create);
        tableScreenshot("table-batteries", () -> show(Page.NETWORK_TABLE_BATTERIES));
        detailScreenshots("detail-battery", first(batteries.getBatteryStream()));

        Network grounds = loadSample(TwoVoltageLevelNetworkFactory::createWithGrounds);
        tableScreenshot("table-grounds", () -> show(Page.NETWORK_TABLE_GROUNDS));
        detailScreenshots("detail-ground", first(grounds.getGroundStream()));

        Network areas = loadSample(EurostagTutorialExample1Factory::createWithTieLinesAndAreas);
        tableScreenshot("table-areas", () -> show(Page.NETWORK_TABLE_AREAS));
        detailScreenshots("detail-area", first(areas.getAreaStream()), "areas.column.boundaries");

        loadSample(EurostagTutorialExample1Factory::createWithVoltageAngleLimit);
        tableScreenshot("table-voltage-angle-limits", () -> show(Page.NETWORK_TABLE_VOLTAGE_ANGLE_LIMITS));

        assertEquals(List.of("table-substations", "detail-substation", "table-voltage-levels", "detail-voltage-level",
                "table-busbar-sections", "detail-busbar-section", "table-buses-bus-branch-view", "table-buses-bus-breaker-view",
                "table-switches", "detail-switch", "table-generators", "detail-generator", "detail-generator-reactive-limits",
                "table-loads", "detail-load", "table-lines", "detail-line", "table-shunt-compensators", "detail-shunt-compensator",
                "detail-shunt-compensator-sections", "table-overload-management-systems", "detail-overload-management-system",
                "detail-overload-management-system-trippings", "table-tie-lines", "detail-tie-line", "table-boundary-lines",
                "detail-boundary-line", "table-transformers", "detail-two-winding-transformer",
                "detail-two-winding-transformer-ratio-tap-changer", "detail-three-winding-transformer", "table-hvdc-lines",
                "detail-hvdc-line", "table-vsc-converter-stations", "detail-vsc-converter-station",
                "table-static-var-compensators", "detail-static-var-compensator", "table-lcc-converter-stations",
                "detail-lcc-converter-station", "table-batteries", "detail-battery", "table-grounds", "detail-ground",
                "table-areas", "detail-area", "detail-area-boundaries", "table-voltage-angle-limits"), writtenScreenshots);
    }

    // The first by id, for screenshots that don't change from a run to the next
    private static <T extends Identifiable<?>> T first(Stream<T> equipments) {
        return equipments.min(Comparator.comparing(Identifiable::getId)).orElseThrow();
    }

    /**
     * The equipment's detail view, opened from its row in the shown table, then each given tab, named after the last
     * part of its title key (e.g. {@code detail.tab.reactiveLimits}: {@code <name>-reactive-limits}).
     */
    private void detailScreenshots(String name, Identifiable<?> equipment, String... tabKeys) {
        Route table = sceneModel().getHistory().getCurrent();
        openDetails(equipment);
        detailScreenshot(name);
        for (String tabKey : tabKeys) {
            selectTab(root, Messages.get(tabKey));
            String suffix = tabKey.substring(tabKey.lastIndexOf('.') + 1).replaceAll("([A-Z])", "-$1").toLowerCase(Locale.ROOT);
            detailScreenshot(name + "-" + suffix);
        }
        // not Back: each tab shown is an entry too
        interact(() -> sceneModel().navigate(table));
    }

    // The smallNodeBreakerWithVoltageLimits sample, plus an overload management system, which no sample network has
    private static Network smallGridWithOverloadManagementSystem() {
        Network network = Network.read(CgmesConformity1Catalog.smallNodeBreaker().dataSource());
        network.getVoltageLevelStream().forEach(vl -> {
            double margin = vl.getNominalV() == 132 ? 0.10 : 0.05;
            vl.setHighVoltageLimit(vl.getNominalV() * (1 + margin))
                    .setLowVoltageLimit(vl.getNominalV() * (1 - margin));
        });
        Line line = network.getLineStream().sorted(Comparator.comparing(Line::getNameOrId)).findFirst().orElseThrow();
        line.getTerminal1().getVoltageLevel().getSubstation().orElseThrow().newOverloadManagementSystem()
                .setId("OMS_" + line.getNameOrId()).setEnabled(true)
                .setMonitoredElementId(line.getId()).setMonitoredElementSide(ThreeSides.ONE)
                .newBranchTripping().setKey("TRIP").setBranchToOperateId(line.getId()).setSideToOperate(TwoSides.TWO)
                .setCurrentLimit(1000).setOpenAction(true).add()
                .add();
        return network;
    }

    // Added and selected, then solved by a load flow, as the tables show solved values
    private Network loadSample(Supplier<Network> sample) throws TimeoutException {
        Network network = sample.get();
        interact(() -> {
            mainModel.addNetwork(network);
            sceneModel().navigate(mainModel.getRoutes().page(Page.NETWORKS, network));
        });
        waitUntil(() -> !mainModel.isBusy(network));
        interact(() -> new Computations(sceneModel(), browser.networkJobs()).runLoadFlow());
        waitUntil(() -> mainModel.getStudy(network).getLoadFlowResult() != null && !mainModel.isBusy(network));
        interact(() -> mainModel.getNotificationsModel().clear());
        return network;
    }

    /**
     * The current view (or the tab pane holding the table), from its top left corner to the right end of the table's columns and the bottom of its last
     * row, at most {@link #TABLE_MAX_HEIGHT} high.
     */
    private void tableScreenshot(String name, Runnable open) {
        interact(open);
        // a tab of the Substations view is laid out a pulse after it's selected
        WaitForAsyncUtils.sleep(500, TimeUnit.MILLISECONDS);
        interact(() -> {
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        TableView<?> table = lookup((Node node) -> node instanceof TableView<?> && shownInScene(node)
                && node.getScene() == stage.getScene()).query();
        Node view = browser.activeTab().content();
        for (Node parent = table.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof TabPane) {
                view = parent;
                break;
            }
        }
        Node croppedView = view;
        interact(() -> {
            Bounds viewBounds = croppedView.localToScene(croppedView.getLayoutBounds());
            Bounds tableBounds = table.localToScene(table.getLayoutBounds());
            double columnsWidth = table.getVisibleLeafColumns().stream().mapToDouble(TableColumn::getWidth).sum();
            double rowsBottom = table.lookupAll(".table-row-cell").stream()
                    .filter(node -> node instanceof TableRow<?> row && row.getItem() != null && row.isVisible())
                    .mapToDouble(node -> node.localToScene(node.getLayoutBounds()).getMaxY())
                    .max().orElse(tableBounds.getMinY() + 40);
            int minX = (int) viewBounds.getMinX();
            int minY = (int) viewBounds.getMinY();
            int maxX = (int) Math.min(viewBounds.getMaxX(), Math.max(tableBounds.getMinX() + columnsWidth + TABLE_MARGIN, TABLE_MIN_WIDTH));
            int maxY = (int) Math.min(Math.min(viewBounds.getMaxY(), tableBounds.getMaxY()), Math.min(rowsBottom + TABLE_MARGIN, minY + TABLE_MAX_HEIGHT));
            write(name, composite().getSubimage(minX, minY, maxX - minX, maxY - minY));
        });
    }

    // The tables of the unselected tabs of the Substations view are visible themselves, inside a hidden tab content
    private static boolean shownInScene(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (!current.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private record BarCase(String situation, Loading loading, VoltageRange range) {
    }

    @Test
    void violationBars() throws IOException {
        Files.createDirectories(OUTPUT_DIRECTORY);
        screenshotBars("tables-loading-bars", List.of(
                new BarCase("No violation", new Loading(72, null), null),
                new BarCase("Permanent limit exceeded", loading("permanent", Integer.MAX_VALUE, 1000, 1120), null),
                new BarCase("Temporary limit exceeded (10 min)", loading("10'", 600, 1200, 1350), null),
                new BarCase("Beyond 200 %", loading("1'", 60, 1500, 2300), null)),
                Messages.get("desktop.common.column.loading"), BarCase::loading, null);
        screenshotBars("tables-voltage-bars", List.of(
                new BarCase("Within the limits", null, new VoltageRange(405, 400, 380, 420, null)),
                new BarCase("Below the low limit", null, voltageRange(372, 380, LimitViolationType.LOW_VOLTAGE)),
                new BarCase("Above the high limit", null, voltageRange(428, 420, LimitViolationType.HIGH_VOLTAGE)),
                new BarCase("Below 80 % of nominal", null, voltageRange(310, 380, LimitViolationType.LOW_VOLTAGE)),
                new BarCase("No high limit", null, new VoltageRange(430, 400, 380, Double.NaN, null))),
                Messages.get("buses.column.voltageRange"), null, BarCase::range);
        assertEquals(List.of("tables-loading-bars", "tables-voltage-bars"), writtenScreenshots);
    }

    // A current violation on a line with a 1000 A permanent limit
    private static Loading loading(String limitName, int acceptableDuration, double limit, double value) {
        return Loading.of(new FlowViolation(new LimitViolation("L", null, null, LimitViolationType.CURRENT, limitName,
                acceptableDuration, limit, 1, value, ThreeSides.ONE, null), 1000));
    }

    // A 400 kV bus, limits 380 and 420 kV
    private static VoltageRange voltageRange(double v, double limit, LimitViolationType type) {
        LimitViolation violation = LimitViolation.builder().subject("VL").type(type).limit(limit).value(v).build();
        return new VoltageRange(v, 400, 380, 420, new VoltageViolation(violation, "VL_0", 400));
    }

    // A table of its own with one row per situation, laid out by a scene that's never shown
    private void screenshotBars(String name, List<BarCase> cases, String barTitle,
                                Function<BarCase, Loading> loading, Function<BarCase, VoltageRange> range) {
        interact(() -> {
            TableView<BarCase> table = barsTable(cases, barTitle, loading, range);
            double width = table.getColumns().stream().mapToDouble(TableColumn::getPrefWidth).sum() + 4;
            Scene scene = new Scene(table, width, 28 * (cases.size() + 1) + 4);
            scene.getStylesheets().add(MainApplication.class.getResource("styles.css").toExternalForm());
            write(name, SwingFXUtils.fromFXImage(scene.snapshot(null), null));
        });
    }

    private static TableView<BarCase> barsTable(List<BarCase> cases, String barTitle,
                                                Function<BarCase, Loading> loading, Function<BarCase, VoltageRange> range) {
        TableView<BarCase> table = new TableView<>();
        TableColumn<BarCase, String> situation = new TableColumn<>("Situation");
        situation.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(cellData.getValue().situation()));
        situation.setPrefWidth(280);
        table.getColumns().add(situation);
        GuiParameters guiParameters = new GuiParameters();
        if (loading != null) {
            TableColumn<BarCase, Loading> column = new TableColumn<>(barTitle);
            TableColumnSupport.configureLoadingColumn(column, loading, () -> guiParameters, (_, _) -> { });
            column.setPrefWidth(210);
            table.getColumns().add(column);
        } else {
            TableColumn<BarCase, VoltageRange> column = new TableColumn<>(barTitle);
            TableColumnSupport.configureVoltageRangeColumn(column, range, () -> guiParameters);
            column.setPrefWidth(190);
            table.getColumns().add(column);
        }
        table.getItems().setAll(cases);
        table.setFixedCellSize(28);
        return table;
    }

    // Menu labels also exist in menus that aren't showing: only a node of a showing window can be pointed at
    private Node shown(String text) {
        return lookup((Node node) -> node instanceof Labeled labeled && text.equals(labeled.getText())
                && node.isVisible() && node.getScene() != null && node.getScene().getWindow().isShowing()).query();
    }

    private void openInput(String key) {
        clickOn(lookup("#inputsButton").lookup(".arrow-button").queryAs(Node.class), Motion.HORIZONTAL_FIRST);
        clickOn(shown(Messages.get(key)), Motion.HORIZONTAL_FIRST);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void openResults(String key) {
        clickOn(shown(Messages.get("main.toolbar.results")), Motion.HORIZONTAL_FIRST);
        clickOn(shown(Messages.get(key)), Motion.HORIZONTAL_FIRST);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void openMap() {
        clickOn(shown(Messages.get("main.toolbar.map")), Motion.HORIZONTAL_FIRST);
        waitForWebViews();
    }

    private static void waitUntil(Callable<Boolean> condition) throws TimeoutException {
        WaitForAsyncUtils.waitFor(60, TimeUnit.SECONDS, condition);
        WaitForAsyncUtils.waitForFxEvents();
    }

    // Diagrams are rendered off the FX thread then laid out by WebKit, with nothing to observe from here
    private static void waitForWebViews() {
        WaitForAsyncUtils.sleep(3, TimeUnit.SECONDS);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void screenshot(String name) {
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> write(name, composite()));
    }

    /**
     * A single control, e.g. a toolbar or a box of checkboxes, as laid out in its view.
     */
    private void screenshotNode(String name, Node node) {
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> {
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            write(name, SwingFXUtils.fromFXImage(node.snapshot(parameters, null), null));
        });
    }

    /**
     * The top left part of a node of the main view, up to the given scene x and height, with the popups showing over it.
     */
    private void screenshotPart(String name, Node node, int maxX, int maxHeight) {
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> {
            Bounds bounds = node.localToScene(node.getLayoutBounds());
            write(name, composite().getSubimage((int) bounds.getMinX(), (int) bounds.getMinY(),
                    Math.min(maxX, (int) bounds.getMaxX()) - (int) bounds.getMinX(), Math.min(maxHeight, (int) bounds.getHeight())));
        });
    }

    /**
     * A scene, whatever part of it the headless screen holds.
     */
    private void screenshotScene(String name, Scene scene) {
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> write(name, SwingFXUtils.fromFXImage(scene.snapshot(null), null)));
    }

    // Read back, so that a file left by an earlier run can't pass for this one's
    private void write(String name, BufferedImage image) {
        try {
            File file = OUTPUT_DIRECTORY.resolve(name + ".png").toFile();
            Files.deleteIfExists(file.toPath());
            assertTrue(ImageIO.write(image, "png", file), name);
            BufferedImage written = ImageIO.read(file);
            assertEquals(image.getWidth(), written.getWidth(), name);
            assertEquals(image.getHeight(), written.getHeight(), name);
            writtenScreenshots.add(name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The main view with the popups (menus, notifications) showing over it, as a user would see it.
     */
    private BufferedImage composite() {
        Scene mainScene = stage.getScene();
        double originX = stage.getX() + mainScene.getX();
        double originY = stage.getY() + mainScene.getY();
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.drawImage(SwingFXUtils.fromFXImage(root.snapshot(null, null), null), 0, 0, null);
        for (Window window : Window.getWindows()) {
            Scene scene = window.getScene();
            if (window != stage && window.isShowing() && scene != null) {
                // the notifications popup sits in the window's bottom right corner, to be moved to the view's
                double x = window.getX() + scene.getX() - originX;
                double y = window.getY() + scene.getY() - originY;
                if (window.getClass() == Popup.class) {
                    x += WIDTH - mainScene.getWidth();
                    y += HEIGHT - mainScene.getHeight();
                }
                graphics.drawImage(SwingFXUtils.fromFXImage(scene.snapshot(null), null),
                        (int) Math.round(x), (int) Math.round(y), null);
            }
        }
        graphics.dispose();
        return image;
    }
}
