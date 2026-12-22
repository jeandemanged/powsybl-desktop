/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.commons.report.ReportNode;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.ListOfContingencyLists;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.loadflow.LoadFlowParameters;
import com.powsybl.loadflow.LoadFlowResult;
import com.powsybl.openrao.commons.PhysicalParameter;
import com.powsybl.openrao.data.crac.api.Crac;
import com.powsybl.openrao.data.raoresult.api.ComputationStatus;
import com.powsybl.openrao.data.raoresult.api.RaoResult;
import com.powsybl.openrao.raoapi.parameters.RaoParameters;
import com.powsybl.powsybldesktop.core.AbstractNetworkTask;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkStructureChange;
import com.powsybl.powsybldesktop.core.NetworkStudy;
import com.powsybl.powsybldesktop.core.UnexpectedErrors;
import com.powsybl.powsybldesktop.limitscaling.LimitScalings;
import com.powsybl.powsybldesktop.limitscaling.OlfLimitScalingSupport;
import com.powsybl.powsybldesktop.loadflow.LoadFlowConvergence;
import com.powsybl.powsybldesktop.loadflow.LoadFlowResultAndReport;
import com.powsybl.powsybldesktop.loadflow.LoadFlowRun;
import com.powsybl.powsybldesktop.navigation.*;
import com.powsybl.powsybldesktop.navigation.AreaNavigationState;
import com.powsybl.powsybldesktop.navigation.GroundNavigationState;
import com.powsybl.powsybldesktop.navigation.NetworkNavigationState;
import com.powsybl.powsybldesktop.navigation.OverloadManagementSystemNavigationState;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.notification.NotificationAction;
import com.powsybl.powsybldesktop.parameters.ParametersModel;
import com.powsybl.powsybldesktop.rao.RaoFailedException;
import com.powsybl.powsybldesktop.rao.RaoParametersSupport;
import com.powsybl.powsybldesktop.rao.RaoResultAndReport;
import com.powsybl.powsybldesktop.rao.RaoResults;
import com.powsybl.powsybldesktop.rao.RaoRun;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.security.SecurityAnalysisResultAndReport;
import com.powsybl.powsybldesktop.security.SecurityAnalysisRun;
import com.powsybl.powsybldesktop.sensitivity.SensitivityAnalysisResultAndReport;
import com.powsybl.powsybldesktop.sensitivity.SensitivityAnalysisRun;
import com.powsybl.powsybldesktop.sensitivity.SensitivityFactorMatrix;
import com.powsybl.powsybldesktop.sensitivity.SensitivityResultRows;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.controls.FullRowMenuItems;
import com.powsybl.powsybldesktop.ui.memory.MemoryController;
import com.powsybl.powsybldesktop.ui.notification.NotificationOverlay;
import com.powsybl.powsybldesktop.ui.notification.NotificationsController;
import com.powsybl.powsybldesktop.ui.parameters.ParametersController;
import com.powsybl.powsybldesktop.ui.study.StudyCommands;
import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SeparateWindows;
import com.powsybl.powsybldesktop.utils.LanguagePreferences;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.UserGuide;
import com.powsybl.powsybldesktop.violations.NetworkViolations;
import com.powsybl.security.SecurityAnalysisParameters;
import com.powsybl.security.limitscaling.LimitScaling;
import com.powsybl.sensitivity.SensitivityAnalysisParameters;
import com.powsybl.sensitivity.SensitivityVariableSet;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Owns the shell built from {@code main-view.fxml} (menu bar, toolbar, center view). Rebuilt in
 * place by {@link #reloadShell()} on a language change, since {@code %key} FXML text is resolved
 * once at load time rather than bound live - the {@link MainModel} instance is carried over to the
 * new controller so no application state is lost.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class MainController extends AbstractDisposableController {
    private static final Logger LOGGER = LoggerFactory.getLogger(MainController.class);

    @FXML
    public BorderPane borderPane;
    @FXML
    public Button backwardButton;
    @FXML
    public Button forwardButton;
    @FXML
    private Menu recentStudiesMenu;
    @FXML
    private Menu windowsMenu;
    @FXML
    private Menu themeMenu;
    @FXML
    public RadioMenuItem languageEnglishItem;
    @FXML
    public RadioMenuItem languageFrenchItem;
    @FXML
    public ToggleButton notificationsButton;
    @FXML
    private Button mapButton;
    @FXML
    private SplitMenuButton inputsButton;
    @FXML
    private SplitMenuButton parametersButton;
    @FXML
    private SplitMenuButton diagnosticsButton;
    @FXML
    private MenuItem userGuidePdfItem;
    @FXML
    private MenuItem userGuideHtmlItem;

    private static final String LOGS_WINDOW = "logs";
    private static final String REPORTS_WINDOW = "reports";
    private static final String PARAMETERS_WINDOW = "parameters";

    private final MainModel mainModel;
    private final SeparateWindows separateWindows;
    // the selected root network, when selected by navigation to show its own equipment rather than by the user, see
    // networkToSelect
    private Network implicitlySelectedRoot;
    private final SceneModel sceneModel;

    private Pages.LoadedPage currentPage;

    private Parent notificationsView;

    private NotificationsController notificationsController;

    private NotificationOverlay notificationOverlay;

    private Stage memoryStage;

    private final UserGuide userGuide = UserGuide.locate();

    // networks whose violations are to be computed once they are no longer busy
    private final Set<Network> pendingViolations = new HashSet<>();

    public MainController(MainModel mainModel) {
        this(mainModel, new SeparateWindows(mainModel, () -> null));
    }

    // separateWindows: kept open across a language change, see reloadShell
    private MainController(MainModel mainModel, SeparateWindows separateWindows) {
        this.mainModel = Objects.requireNonNull(mainModel);
        this.separateWindows = separateWindows;
        separateWindows.setMainWindow(() -> borderPane.getScene() == null ? null : borderPane.getScene().getWindow());
        this.sceneModel = SceneModel.main(mainModel, separateWindows);
        mainModel.setNetworkChangeGuard(separateWindows::confirmNetworkChange);
    }

    @FXML
    protected void onSaveStudy() {
        StudyCommands.save(borderPane.getScene().getWindow(), sceneModel);
    }

    @FXML
    protected void onLoadStudy() {
        StudyCommands.load(borderPane.getScene().getWindow(), sceneModel);
    }

    @FXML
    protected void onExit() {
        if (confirmExit(borderPane.getScene().getWindow(), mainModel)) {
            Platform.exit();
        }
    }

    // nothing tracks whether a network was changed since it was loaded, so any loaded network may hold unsaved data
    static boolean confirmExit(Window owner, MainModel mainModel) {
        if (mainModel.getNetworks().isEmpty() || !mainModel.getParametersModel().getGuiParameters().isConfirmExit()) {
            return true;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, Messages.get("main.exit.confirmMessage"), ButtonType.YES, ButtonType.NO);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }

    @FXML
    protected void onUserGuidePdf() {
        userGuide.pdf().ifPresent(MainController::openWithSystem);
    }

    @FXML
    protected void onUserGuideHtml() {
        userGuide.html().ifPresent(MainController::openWithSystem);
    }

    private static void openWithSystem(Path file) {
        try {
            Desktop.getDesktop().open(file.toFile());
        } catch (IOException e) {
            LOGGER.warn("Could not open {}", file, e);
        }
    }

    @FXML
    protected void onMemory() {
        if (memoryStage != null) {
            memoryStage.requestFocus();
            memoryStage.toFront();
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("ui/memory/memory-view.fxml"), Messages.bundle());
        Parent root;
        try {
            root = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        root.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/powsybl/powsybldesktop/styles.css")).toExternalForm());
        MemoryController controller = loader.getController();

        memoryStage = new Stage();
        memoryStage.initOwner(borderPane.getScene().getWindow());
        memoryStage.setTitle(Messages.get("main.menu.help.memory"));
        memoryStage.getIcons().add(new Image(
                Objects.requireNonNull(MainApplication.class.getResourceAsStream("logo.png"))));
        memoryStage.setScene(new Scene(root));
        memoryStage.setResizable(false);
        memoryStage.setOnHidden(_ -> {
            controller.dispose();
            memoryStage = null;
        });
        memoryStage.show();
    }

    @FXML
    protected void onAbout() {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("ui/about/about-view.fxml"), Messages.bundle());
        Parent root;
        try {
            root = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(borderPane.getScene().getWindow());
        dialog.setTitle(Messages.get("main.about"));
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(root);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
        stage.getIcons().add(new Image(
                Objects.requireNonNull(MainApplication.class.getResourceAsStream("logo.png"))
        ));

        dialog.showAndWait();
    }

    @FXML
    protected void onLanguageEnglish() {
        onLanguageChange(Locale.ENGLISH);
    }

    @FXML
    protected void onLanguageFrench() {
        onLanguageChange(Locale.FRENCH);
    }

    // one radio item per AtlantaFX theme, applied live to every window (no shell reload: a theme is the user agent
    // stylesheet, see AppTheme)
    private void buildThemeMenu() {
        ToggleGroup themeToggleGroup = new ToggleGroup();
        for (AppTheme theme : AppTheme.values()) {
            RadioMenuItem item = new RadioMenuItem(theme.displayName());
            item.setToggleGroup(themeToggleGroup);
            item.setSelected(theme == AppTheme.current());
            item.setOnAction(_ -> theme.select());
            themeMenu.getItems().add(item);
        }
    }

    private void onLanguageChange(Locale locale) {
        LanguagePreferences.save(locale);
        Locale.setDefault(locale);
        reloadShell();
    }

    /**
     * Rebuilds the shell FXML under the now-current {@link Locale#getDefault()} and swaps it into
     * the existing {@link Stage}'s scene, carrying {@link #mainModel} over to the new controller so
     * loaded networks, notifications, reports and navigation history survive the reload. The current
     * center view is re-resolved too (see the end of {@link #initialize()}), since it was loaded from
     * FXML under the old bundle as well. Separate windows are kept, their views rebuilt the same way.
     */
    private void reloadShell() {
        Stage stage = (Stage) borderPane.getScene().getWindow();
        disposeShell();
        MainController newController = new MainController(mainModel, separateWindows);
        FXMLLoader loader = new FXMLLoader(getClass().getResource("main-view.fxml"), Messages.bundle());
        loader.setControllerFactory(_ -> newController);
        try {
            stage.getScene().setRoot(loader.load());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        separateWindows.relocalize();
    }

    @Override
    public void dispose() {
        separateWindows.closeAll();
        disposeShell();
    }

    private void disposeShell() {
        disposeCurrentPage();
        if (notificationsController != null) {
            notificationsController.dispose();
        }
        // this overlay stops listening to notifications, so its cards would otherwise stay on screen forever
        if (notificationOverlay != null) {
            notificationOverlay.dispose();
        }
        if (memoryStage != null) {
            memoryStage.close();
        }
        super.dispose();
    }

    @FXML
    protected void onLoadFlow() {
        Network selectedNetwork = mainModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // never run a load flow on a subnetwork, only on its root - a subnetwork-scoped run would ignore
        // whatever ties it to the rest of the merged network (e.g. a tie line straddling two subnetworks)
        Network network = selectedNetwork.getNetwork();

        if (refuseIfBusy(network)) {
            return;
        }
        LoadFlowParameters parameters = copyParameters(mainModel.getParametersModel().loadFlowParametersProperty().getValue());
        NetworkStudy study = mainModel.getStudy(network);
        List<LimitScaling> limitScalings = study.getEnabledLimitScalings();
        int limitScalingsRevision = study.limitScalingsRevisionProperty().get();
        Service<LoadFlowResultAndReport> loadFlowService = new Service<>() {
            @Override
            protected Task<LoadFlowResultAndReport> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected LoadFlowResultAndReport compute() throws Exception {
                        return LoadFlowRun.run(network, parameters, limitScalings);
                    }
                };
            }
        };
        Notification runningNotification = Notification.createRunning("main.loadFlow.running", loadFlowService::cancel);
        mainModel.getNotificationsModel().add(runningNotification);

        loadFlowService.setOnSucceeded(event -> {
            LoadFlowResultAndReport loadFlowResultAndReport = (LoadFlowResultAndReport) event.getSource().getValue();
            mainModel.getStudy(network).setLoadFlowResult(loadFlowResultAndReport.loadFlowResult());
            study.setViolations(loadFlowResultAndReport.violations());
            mainModel.setUpdate();
            // scalings changed during the run: its violations are already outdated
            if (study.limitScalingsRevisionProperty().get() != limitScalingsRevision) {
                computeViolations(network);
            }
            mainModel.addReport(loadFlowResultAndReport.reportNode());
            mainModel.getNotificationsModel().replace(runningNotification,
                    loadFlowOutcome(runningNotification.startTimestamp(), loadFlowResultAndReport));
        });

        loadFlowService.setOnFailed(event -> {
            Throwable exception = event.getSource().getException();
            LOGGER.error(exception.toString(), exception);

            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", _ ->
                    mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS)));

            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createError(runningNotification.startTimestamp(), "main.loadFlow.failed", viewLogsAction));
        });
        loadFlowService.setOnCancelled(_ -> mainModel.getNotificationsModel().replace(runningNotification,
                Notification.createCancelled(runningNotification.startTimestamp(), "main.loadFlow.cancelled")));
        mainModel.getStudy(network).trackComputation(loadFlowService);
        loadFlowService.start();
    }

    // A load flow writes the network, which every other background job reads (including a cancelled computation
    // still winding down): a computation only starts on a network no other job uses
    private boolean refuseIfBusy(Network rootNetwork) {
        if (mainModel.isBusy(rootNetwork)) {
            mainModel.getNotificationsModel().add(Notification.createError(Instant.now(), "main.networkBusy"));
            return true;
        }
        return false;
    }

    // Snapshots taken on the FX thread: a run must not see the parameters window's in-place edits made meanwhile
    private static LoadFlowParameters copyParameters(LoadFlowParameters parameters) {
        return parameters.copy();
    }

    // completing without exception doesn't mean converged - the outcome reflects the components' convergence
    private Notification loadFlowOutcome(Instant start, LoadFlowResultAndReport loadFlowResultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_COMPONENTS)));
        NotificationAction viewReportAction = new NotificationAction("main.report.viewReport", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.REPORTS,
                        ReportNavigationState.create(loadFlowResultAndReport.reportNode()))));
        return switch (LoadFlowConvergence.of(loadFlowResultAndReport.loadFlowResult())) {
            case CONVERGED -> Notification.createSuccess(start, "main.loadFlow.completed", viewResultsAction, viewReportAction);
            case PARTIALLY_CONVERGED -> Notification.createPartialSuccess(start, "main.loadFlow.partiallyConverged", viewResultsAction, viewReportAction);
            case NOT_CONVERGED -> Notification.createError(start, "main.loadFlow.notConverged", viewResultsAction, viewReportAction);
        };
    }

    @FXML
    protected void onSecurityAnalysis() {
        Network selectedNetwork = mainModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // same rationale as onLoadFlow: never run on a subnetwork, only on its root
        Network network = selectedNetwork.getNetwork();

        if (refuseIfBusy(network)) {
            return;
        }
        SecurityAnalysisParameters parameters = SecurityAnalysisRun.copyParameters(mainModel.getParametersModel().securityAnalysisParametersProperty().getValue());
        ContingencyList contingencyList = enabledContingencies(network);
        List<LimitScaling> limitScalings = mainModel.getStudy(network).getEnabledLimitScalings();
        if (!confirmLimitScalings(limitScalings)) {
            return;
        }

        SecurityAnalysisRun run = SecurityAnalysisRun.prepare(network, contingencyList, parameters, limitScalings);
        Service<SecurityAnalysisResultAndReport> securityAnalysisService = new Service<>() {
            @Override
            protected Task<SecurityAnalysisResultAndReport> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected SecurityAnalysisResultAndReport compute() throws Exception {
                        return run.compute();
                    }
                };
            }
        };
        Notification runningNotification = Notification.createRunning("main.securityAnalysis.running", securityAnalysisService::cancel);
        mainModel.getNotificationsModel().add(runningNotification);

        securityAnalysisService.setOnSucceeded(event -> {
            run.restoreVariantAccess();
            SecurityAnalysisResultAndReport securityAnalysisResultAndReport = (SecurityAnalysisResultAndReport) event.getSource().getValue();
            mainModel.getStudy(network).setSecurityAnalysisLimitScalings(run.limitScalings());
            mainModel.getStudy(network).setSecurityAnalysisResult(securityAnalysisResultAndReport.securityAnalysisResult());
            mainModel.setUpdate();
            mainModel.addReport(securityAnalysisResultAndReport.reportNode());
            mainModel.getNotificationsModel().replace(runningNotification,
                    securityAnalysisOutcome(runningNotification.startTimestamp(), securityAnalysisResultAndReport));
        });

        securityAnalysisService.setOnFailed(event -> {
            run.restoreVariantAccess();
            Throwable exception = event.getSource().getException();
            LOGGER.error(exception.toString(), exception);

            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", _ ->
                    mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS)));

            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createError(runningNotification.startTimestamp(), "main.securityAnalysis.failed", viewLogsAction));
        });
        securityAnalysisService.setOnCancelled(_ -> {
            // a cancelled computation may still be running, until OpenLoadFlow notices
            run.computation().ifPresentOrElse(future -> future.whenComplete((_, _) -> Platform.runLater(run::restoreVariantAccess)),
                    run::restoreVariantAccess);
            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createCancelled(runningNotification.startTimestamp(), "main.securityAnalysis.cancelled"));
        });
        mainModel.getStudy(network).trackComputation(securityAnalysisService);
        securityAnalysisService.start();
    }

    private ContingencyList enabledContingencies(Network network) {
        NetworkStudy study = mainModel.getStudy(network);
        return new ListOfContingencyLists(network.getNameOrId(),
                study.getContingencyLists().stream().filter(list -> study.contingencyListEnabledProperty(list).get()).toList());
    }

    // Open Load Flow skips the limit scalings it doesn't support with a mere log line: the user decides whether to run
    // without them. One it would fail on is refused.
    private boolean confirmLimitScalings(List<LimitScaling> limitScalings) {
        List<String> failing = new ArrayList<>();
        List<String> notApplied = new ArrayList<>();
        for (int i = 0; i < limitScalings.size(); i++) {
            OlfLimitScalingSupport.Support support = OlfLimitScalingSupport.of(limitScalings.get(i));
            String line = Messages.get("main.securityAnalysis.limitScaling", i + 1, String.join(" ", support.reasons()));
            switch (support.status()) {
                case FAILS -> failing.add(line);
                case NOT_APPLIED, PARTIALLY_APPLIED -> notApplied.add(line);
                case APPLIED -> {
                    // nothing to tell
                }
            }
        }
        if (!failing.isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.ERROR, Messages.get("main.securityAnalysis.limitScalingsFail", String.join("\n", failing)), ButtonType.OK);
            alert.initOwner(borderPane.getScene().getWindow());
            alert.setHeaderText(null);
            alert.showAndWait();
            return false;
        }
        if (notApplied.isEmpty()) {
            return true;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, Messages.get("main.securityAnalysis.limitScalingsNotApplied", String.join("\n", notApplied)),
                ButtonType.YES, ButtonType.NO);
        alert.initOwner(borderPane.getScene().getWindow());
        alert.setHeaderText(null);
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }

    // completing without exception doesn't mean the base case converged - without it, no contingency was simulated
    private Notification securityAnalysisOutcome(Instant start, SecurityAnalysisResultAndReport securityAnalysisResultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS)));
        NotificationAction viewReportAction = new NotificationAction("main.report.viewReport", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.REPORTS,
                        ReportNavigationState.create(securityAnalysisResultAndReport.reportNode()))));
        if (securityAnalysisResultAndReport.securityAnalysisResult().getPreContingencyResult().getStatus()
                != LoadFlowResult.ComponentResult.Status.CONVERGED) {
            return Notification.createError(start, "main.securityAnalysis.preContingencyNotConverged", viewResultsAction, viewReportAction);
        }
        return Notification.createSuccess(start, "main.securityAnalysis.completed", viewResultsAction, viewReportAction);
    }

    @FXML
    protected void onSensitivityAnalysis() {
        Network selectedNetwork = mainModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // same rationale as onLoadFlow: never run on a subnetwork, only on its root
        Network network = selectedNetwork.getNetwork();

        if (refuseIfBusy(network)) {
            return;
        }
        NetworkStudy study = mainModel.getStudy(network);
        SensitivityAnalysisParameters parameters = SensitivityAnalysisRun.copyParameters(
                mainModel.getParametersModel().sensitivityAnalysisParametersProperty().getValue(),
                mainModel.getParametersModel().sensitivityAnalysisModeProperty().getValue());
        boolean dc = parameters.getLoadFlowParameters().isDc();
        List<SensitivityFactorMatrix> matrices = List.copyOf(study.getSensitivityFactorMatrices());
        List<SensitivityVariableSet> variableSets = List.copyOf(study.getSensitivityVariableSets());
        ContingencyList contingencyList = enabledContingencies(network);
        if (matrices.isEmpty()) {
            showSensitivityRefusal(Messages.get("main.sensitivityAnalysis.noFactors", Messages.get("main.toolbar.sensitivityFactors")));
            return;
        }

        SensitivityAnalysisRun run = SensitivityAnalysisRun.prepare(network, matrices, variableSets, contingencyList, parameters);
        Service<SensitivityAnalysisResultAndReport> sensitivityAnalysisService = new Service<>() {
            @Override
            protected Task<SensitivityAnalysisResultAndReport> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected SensitivityAnalysisResultAndReport compute() throws Exception {
                        return run.compute();
                    }
                };
            }
        };
        Notification runningNotification = Notification.createRunning("main.sensitivityAnalysis.running", sensitivityAnalysisService::cancel);
        mainModel.getNotificationsModel().add(runningNotification);

        sensitivityAnalysisService.setOnSucceeded(event -> {
            run.restoreVariantAccess();
            SensitivityAnalysisResultAndReport resultAndReport = (SensitivityAnalysisResultAndReport) event.getSource().getValue();
            study.setSensitivityAnalysisResult(resultAndReport.sensitivityAnalysisResult(), matrices, dc);
            mainModel.setUpdate();
            mainModel.addReport(resultAndReport.reportNode());
            mainModel.getNotificationsModel().replace(runningNotification,
                    sensitivityAnalysisOutcome(runningNotification.startTimestamp(), resultAndReport));
        });
        sensitivityAnalysisService.setOnFailed(event -> {
            run.restoreVariantAccess();
            Throwable exception = event.getSource().getException();
            if (exception instanceof SensitivityAnalysisRun.UnsupportedFactorsException unsupported) {
                mainModel.getNotificationsModel().remove(runningNotification);
                showSensitivityRefusal(Messages.get(dc ? "main.sensitivityAnalysis.unsupportedDc" : "main.sensitivityAnalysis.unsupportedAc",
                        String.join("\n", unsupported.problems())));
                return;
            }
            LOGGER.error(exception.toString(), exception);

            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", _ ->
                    mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS)));

            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createError(runningNotification.startTimestamp(), "main.sensitivityAnalysis.failed", viewLogsAction));
        });
        sensitivityAnalysisService.setOnCancelled(_ -> {
            // a cancelled computation may still be running, until OpenLoadFlow notices
            run.computation().ifPresentOrElse(future -> future.whenComplete((_, _) -> Platform.runLater(run::restoreVariantAccess)),
                    run::restoreVariantAccess);
            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createCancelled(runningNotification.startTimestamp(), "main.sensitivityAnalysis.cancelled"));
        });
        study.trackComputation(sensitivityAnalysisService);
        sensitivityAnalysisService.start();
    }

    // a single factor Open Load Flow doesn't support fails the whole analysis: refused, with every reason (see
    // SensitivityAnalysisRun.compute)
    private void showSensitivityRefusal(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.initOwner(borderPane.getScene().getWindow());
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    // a failed base case throws (the run fails); a failed contingency has no values
    private Notification sensitivityAnalysisOutcome(Instant start, SensitivityAnalysisResultAndReport resultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS)));
        NotificationAction viewReportAction = new NotificationAction("main.report.viewReport", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.REPORTS,
                        ReportNavigationState.create(resultAndReport.reportNode()))));
        long failed = resultAndReport.sensitivityAnalysisResult().getStateStatuses().stream()
                .filter(status -> SensitivityResultRows.status(status) == SensitivityResultRows.Status.FAILURE)
                .count();
        if (failed > 0) {
            return Notification.createPartialSuccess(start, "main.sensitivityAnalysis.contingenciesFailed", viewResultsAction, viewReportAction)
                    .withMessageArgs(failed);
        }
        return Notification.createSuccess(start, "main.sensitivityAnalysis.completed", viewResultsAction, viewReportAction);
    }

    @FXML
    protected void onRao() {
        Network selectedNetwork = mainModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // same rationale as onLoadFlow: never run on a subnetwork, only on its root
        Network network = selectedNetwork.getNetwork();

        if (refuseIfBusy(network)) {
            return;
        }
        NetworkStudy study = mainModel.getStudy(network);
        ParametersModel parametersModel = mainModel.getParametersModel();
        RaoParameters parameters = RaoRun.copyParameters(parametersModel.raoParametersProperty().getValue(), parametersModel.raoModeProperty().getValue());
        boolean dc = RaoParametersSupport.sensitivityParameters(parameters).getLoadFlowParameters().isDc();
        boolean fastRao = parametersModel.fastRaoProperty().get();
        Crac crac = study.getCrac();
        int cracRevision = study.cracRevisionProperty().get();
        if (!checkRao(network, crac, parameters, fastRao)) {
            return;
        }
        // only the CRAC's JSON here, read back for the network by the task (see RaoRun)
        RaoRun run = RaoRun.prepare(network, crac, parameters, fastRao);

        Service<RaoResultAndReport> raoService = new Service<>() {
            @Override
            protected Task<RaoResultAndReport> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected RaoResultAndReport compute() throws Exception {
                        return run.compute();
                    }
                };
            }
        };
        Notification runningNotification = Notification.createRunning("main.rao.running", raoService::cancel);
        mainModel.getNotificationsModel().add(runningNotification);

        raoService.setOnSucceeded(event -> {
            RaoResultAndReport resultAndReport = (RaoResultAndReport) event.getSource().getValue();
            study.setRaoResult(resultAndReport.raoResult(), resultAndReport.crac(), crac, cracRevision, dc);
            mainModel.setUpdate();
            mainModel.addReport(resultAndReport.reportNode());
            mainModel.getNotificationsModel().replace(runningNotification, raoOutcome(runningNotification.startTimestamp(), resultAndReport));
        });
        raoService.setOnFailed(event -> raoFailed(runningNotification, event.getSource().getException()));
        // the RAO, told to stop, goes on with its copies of the network and the CRAC until it next checks (see RaoRun)
        raoService.setOnCancelled(_ -> mainModel.getNotificationsModel().replace(runningNotification,
                Notification.createCancelled(runningNotification.startTimestamp(), "main.rao.cancelled")));
        study.trackComputation(raoService);
        raoService.start();
    }

    private void raoFailed(Notification runningNotification, Throwable exception) {
        if (exception instanceof RaoFailedException failure) {
            // OpenRAO's own failure, told by its report
            mainModel.addReport(failure.getReportNode());
            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createError(runningNotification.startTimestamp(), "main.rao.failedWithDetails", viewReportAction(failure.getReportNode()))
                            .withMessageArgs(failure.getMessage()));
            return;
        }
        if (exception instanceof RaoRun.CracNotReadableException notReadable) {
            mainModel.getNotificationsModel().replace(runningNotification,
                    Notification.createError(runningNotification.startTimestamp(), "main.rao.failedWithDetails")
                            .withMessageArgs(Messages.get("main.rao.cracNotReadable", notReadable.getMessage())));
            return;
        }
        LOGGER.error(exception.toString(), exception);
        NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS)));
        mainModel.getNotificationsModel().replace(runningNotification,
                Notification.createError(runningNotification.startTimestamp(), "main.rao.failed", viewLogsAction));
    }

    // refused beforehand, with every reason, rather than letting OpenRAO fail on the first one
    private boolean checkRao(Network network, Crac crac, RaoParameters parameters, boolean fastRao) {
        if (crac == null) {
            showRaoRefusal(Messages.get("main.rao.noCrac", Messages.get("main.toolbar.crac")));
            return false;
        }
        List<String> problems = RaoRun.problems(network, crac, parameters, fastRao);
        if (problems.isEmpty()) {
            return true;
        }
        showRaoRefusal(Messages.get("main.rao.problems", String.join("\n", problems)));
        return false;
    }

    private void showRaoRefusal(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.initOwner(borderPane.getScene().getWindow());
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private NotificationAction viewReportAction(ReportNode reportNode) {
        return new NotificationAction("main.report.viewReport", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.REPORTS, ReportNavigationState.create(reportNode))));
    }

    // OpenRAO's result tells whether the flows are secure only (CASTOR doesn't implement the angle and voltage checks)
    private Notification raoOutcome(Instant start, RaoResultAndReport resultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", _ ->
                mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_RAO_RESULTS)));
        NotificationAction viewReportAction = viewReportAction(resultAndReport.reportNode());
        RaoResult result = resultAndReport.raoResult();
        if (RaoResults.status(result) == ComputationStatus.PARTIAL_FAILURE) {
            return Notification.createPartialSuccess(start, "main.rao.partialFailure", viewResultsAction, viewReportAction);
        }
        if (!resultAndReport.crac().getFlowCnecs().isEmpty() && !result.isSecure(PhysicalParameter.FLOW)) {
            return Notification.createPartialSuccess(start, "main.rao.unsecure", viewResultsAction, viewReportAction);
        }
        return Notification.createSuccess(start, "main.rao.completed", viewResultsAction, viewReportAction);
    }

    // Builds the search index for a newly-selected network once, in the background - a network already cached
    // (or already building) is left alone. MainModel.setNetwork sets the cached status before notifying this
    // listener, so the BUILDING state set here is not overwritten and SearchBoxController shows "Indexing...".
    private void ensureSearchIndex(Network network) {
        if (network == null) {
            return;
        }
        NetworkStudy study = mainModel.getStudy(network);
        if (study.getSearchIndex(network) != null || study.isSearchIndexBuilding(network)) {
            return;
        }
        Instant startTimestamp = Instant.now();
        mainModel.searchIndexStateProperty().setValue(NetworkSearchIndex.State.BUILDING);
        Service<NetworkSearchIndex> searchIndexService = new Service<>() {
            @Override
            protected Task<NetworkSearchIndex> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected NetworkSearchIndex compute() {
                        return NetworkSearchIndex.build(network);
                    }
                };
            }
        };
        searchIndexService.setOnSucceeded(event -> {
            NetworkSearchIndex index = (NetworkSearchIndex) event.getSource().getValue();
            // the network can be a subnetwork, while getNetworks() only holds root networks
            if (mainModel.getNetworks().contains(network.getNetwork())) {
                mainModel.setSearchIndex(network, index);
            } else {
                // the network was removed while its index was still building - don't resurrect a cache entry for it
                index.close();
            }
        });
        searchIndexService.setOnFailed(event -> {
            Throwable exception = event.getSource().getException();
            LOGGER.error(exception.toString(), exception);
            if (network.equals(mainModel.getNetwork())) {
                mainModel.searchIndexStateProperty().setValue(NetworkSearchIndex.State.FAILED);
            }
            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", _ ->
                    mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS)));
            mainModel.getNotificationsModel().add(Notification.createError(startTimestamp, "main.search.indexFailed", viewLogsAction));
        });
        study.trackSearchIndexBuild(network, searchIndexService);
        searchIndexService.start();
    }

    // Every loaded network (imported, merged, detached...) gets its violations computed once, in the background; load
    // flow runs and limit scaling changes recompute them afterwards (see onLoadFlow). A detached subnetwork's former
    // root keeps its cache: the views skip the violations of equipment no longer in the network.
    // While the network is busy (e.g. a load flow writing it, or the previous computation of its violations), the
    // computation waits for it to be free, several requests meanwhile making a single computation.
    private void computeViolations(Network network) {
        if (!mainModel.getNetworks().contains(network)) {
            return;
        }
        NetworkStudy study = mainModel.getStudy(network);
        if (study.isBusy()) {
            if (pendingViolations.add(network)) {
                study.busyProperty().addListener(new ChangeListener<>() {
                    @Override
                    public void changed(ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean busy) {
                        if (!busy) {
                            observable.removeListener(this);
                            pendingViolations.remove(network);
                            computeViolations(network);
                        }
                    }
                });
            }
            return;
        }
        List<LimitScaling> limitScalings = study.getEnabledLimitScalings();
        Service<NetworkViolations> violationsService = new Service<>() {
            @Override
            protected Task<NetworkViolations> createTask() {
                return new AbstractNetworkTask<>(mainModel, network) {
                    @Override
                    protected NetworkViolations compute() {
                        return NetworkViolations.compute(network, LimitScalings.limitsComputer(limitScalings));
                    }
                };
            }
        };
        violationsService.setOnSucceeded(event -> {
            if (mainModel.getNetworks().contains(network)) {
                mainModel.getStudy(network).setViolations((NetworkViolations) event.getSource().getValue());
                mainModel.setUpdate();
            }
        });
        violationsService.setOnFailed(event -> UnexpectedErrors.report(event.getSource().getException()));
        mainModel.getStudy(network).trackComputation(violationsService);
        violationsService.start();
    }

    private void listenToLimitScalings(Network network) {
        listenerManager.listen(mainModel.getStudy(network).limitScalingsRevisionProperty(), (_, _, _) -> computeViolations(network));
    }

    // Bus-view merged buses are recalculated on every topology change (switch open/close, terminal
    // connect/disconnect) - both of which route through mainModel.setUpdate() - so the cached index's BUS entries
    // need refreshing too, unlike every other equipment kind (see NetworkSearchIndex's class javadoc). Cheap
    // enough (proportional to bus count, not the whole network) to run synchronously, unlike the initial build;
    // a no-op if the current network has no cached index yet (still building, or none requested). Scoped to just
    // the voltage level the change was confined to when known, cheaper still than the whole-network fallback
    // used when it isn't (e.g. after a load flow run).
    private void onStructureChange(NetworkStructureChange change) {
        mainModel.getStudy(change.rootNetwork()).getSearchIndexes()
                .forEach((network, index) -> index.applyStructureChange(network, change.created(), change.removed()));
        separateWindows.closeRemoved(change.rootNetwork(), change.removed());
    }

    private void refreshSearchIndexBuses() {
        Network network = mainModel.getNetwork();
        if (network == null) {
            return;
        }
        NetworkSearchIndex index = mainModel.getStudy(network).getSearchIndex(network);
        if (index == null) {
            return;
        }
        VoltageLevel voltageLevel = mainModel.getUpdatedVoltageLevel();
        if (voltageLevel != null) {
            index.refreshBuses(voltageLevel);
        } else {
            index.refreshBuses(network);
        }
    }

    private void detachSceneView(NavigationType type) {
        if (type == NavigationType.MAP) {
            separateWindows.openFollowingSelection(type.name(), () -> viewTitle(type), pageFactory(type));
        } else {
            separateWindows.open(type.name(), () -> viewTitle(type), pageFactory(type));
        }
    }

    private static Function<SceneModel, SeparateWindows.View> pageFactory(NavigationType type) {
        return scene -> {
            Pages.LoadedPage page = Pages.load(type, scene);
            return new SeparateWindows.View(page.root(), page.controller());
        };
    }

    private String viewTitle(NavigationType type) {
        Network network = mainModel.getNetwork();
        // the map shows the whole root network
        if (network != null && type == NavigationType.MAP) {
            network = network.getNetwork();
        }
        return (network == null ? NavigationEvent.create(type) : NavigationEvent.create(type, NetworkNavigationState.create(network))).describe();
    }

    @FXML
    private void initialize() {
        // a reloaded shell replaces the previous one's, whose navigation is gone
        UnexpectedErrors.install(mainModel, () -> mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS)));
        userGuidePdfItem.setDisable(userGuide.pdf().isEmpty());
        userGuideHtmlItem.setDisable(userGuide.html().isEmpty());
        mainModel.getNavigationHistory().setGuard(event -> {
            Network target = networkToSelect(event);
            return target == null || mainModel.confirmNetworkChange(target);
        });
        // MainModel briefly sets this property to null before every real dispatch, to force the listener
        // to fire even when navigating to a content-equal NavigationEvent - ignore that transient value
        listenerManager.listen(mainModel.getNavigationHistory().currentEventProperty(), (_, _, newValue) -> {
            if (newValue != null) {
                onNavigationEvent(newValue);
            }
        });
        listenerManager.listen(mainModel.networkProperty(), (_, _, newValue) -> {
            // selected otherwise, e.g. by the user in the networks view
            if (newValue != implicitlySelectedRoot) {
                implicitlySelectedRoot = null;
            }
            ensureSearchIndex(newValue);
        });
        listenerManager.listen(mainModel.structureChangeProperty(), (_, _, change) -> {
            if (change != null) {
                onStructureChange(change);
            }
        });
        listenerManager.listen(mainModel.updateProperty(), (_, _, _) -> refreshSearchIndexBuses());
        listenerManager.listen(mainModel.getNetworks(), (ListChangeListener<Network>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(network -> {
                    computeViolations(network);
                    listenToLimitScalings(network);
                });
            }
        });
        // after a language reload, which replaces this controller
        mainModel.getNetworks().forEach(this::listenToLimitScalings);
        listenerManager.listen(mainModel.getRecentStudies().getFiles(), (ListChangeListener<Path>) _ -> updateRecentStudiesMenu());
        updateRecentStudiesMenu();
        listenerManager.listen(separateWindows.getOpenWindows(), (ListChangeListener<SeparateWindows.DetachedWindow>) change -> updateWindowsMenu());
        // also on showing: windows' names and tabs change without changing the list
        windowsMenu.setOnShowing(_ -> updateWindowsMenu());
        updateWindowsMenu();
        separateWindows.addDragToOpen(mapButton, NavigationType.MAP.name(), () -> detachSceneView(NavigationType.MAP));
        initLastUsedViewButton(inputsButton, List.of(
                new MenuView(NavigationType.CONTINGENCIES, "main.toolbar.contingencies", "mdi2f-flash-off", NavigationType.CONTINGENCIES.name(),
                        this::onContingencies, () -> detachSceneView(NavigationType.CONTINGENCIES)),
                new MenuView(NavigationType.LIMIT_SCALINGS, "main.toolbar.limitScalings", "mdi2t-tune-vertical", NavigationType.LIMIT_SCALINGS.name(),
                        this::onLimitScalings, () -> detachSceneView(NavigationType.LIMIT_SCALINGS)),
                new MenuView(NavigationType.SENSITIVITY_FACTORS, "main.toolbar.sensitivityFactors", "mdi2m-matrix", NavigationType.SENSITIVITY_FACTORS.name(),
                        this::onSensitivityFactors, () -> detachSceneView(NavigationType.SENSITIVITY_FACTORS)),
                new MenuView(NavigationType.CRAC, "main.toolbar.crac", "mdi2s-shield-alert-outline", NavigationType.CRAC.name(),
                        this::onCrac, () -> detachSceneView(NavigationType.CRAC))));
        separateWindows.addDragToOpen(parametersButton, PARAMETERS_WINDOW, this::detachParameters);
        initParametersMenu();
        initLastUsedViewButton(diagnosticsButton, List.of(
                new MenuView(NavigationType.REPORTS, "main.toolbar.reports", "mdi2f-file-check", REPORTS_WINDOW, this::onReports, this::detachReports),
                new MenuView(NavigationType.LOGS, "main.toolbar.logs", "mdi2f-file-alert", LOGS_WINDOW, this::onLogs, this::detachLogs)));

        FXMLLoader notificationsLoader = new FXMLLoader(getClass().getResource("ui/notification/notifications-view.fxml"), Messages.bundle());
        try {
            notificationsView = notificationsLoader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        notificationsController = notificationsLoader.getController();
        notificationsController.setMainModel(mainModel);

        notificationsButton.setSelected(mainModel.getNotificationsModel().isPanelOpen());
        borderPane.setRight(mainModel.getNotificationsModel().isPanelOpen() ? notificationsView : null);

        listenerManager.listen(mainModel.getNotificationsModel().getNotifications(), (ListChangeListener<Notification>) change -> {
            while (change.next()) {
                if (change.wasReplaced()) {
                    for (int i = 0; i < change.getRemovedSize(); i++) {
                        Notification previous = change.getRemoved().get(i);
                        Notification current = mainModel.getNotificationsModel().getNotifications().get(change.getFrom() + i);
                        notificationOverlay().replace(previous, current);
                    }
                } else if (change.wasAdded()) {
                    // besides RUNNING ones, errors are added directly, and so is the outcome of a run whose
                    // RUNNING notification was dismissed (see NotificationsModel.replace)
                    change.getAddedSubList().forEach(notification -> notificationOverlay().show(notification));
                } else if (change.wasRemoved() && notificationOverlay != null) {
                    change.getRemoved().forEach(notificationOverlay::remove);
                }
            }
        });

        borderPane.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getButton() == MouseButton.BACK) {
                onNavigateBackward();
            } else if (event.getButton() == MouseButton.FORWARD) {
                onNavigateForward();
            }
        });

        // navigationPast changes on every move through history - including a tree selection (e.g. NetworksController,
        // SubstationsController) that records history with notify=false to avoid re-triggering the view swap below -
        // so, unlike onNavigationEvent, this is the one place that catches every case the title needs refreshing.
        listenerManager.listen(mainModel.getNavigationHistory().getPast(), (ListChangeListener<NavigationEvent>) change -> {
            while (change.next()) {
                // consumed only to satisfy the Change cursor contract - the title is derived from the list's
                // current tail below, regardless of what kind of change (add/remove/permutation) occurred
            }
            if (!mainModel.getNavigationHistory().getPast().isEmpty()) {
                updateStageTitle(mainModel.getNavigationHistory().getPast().getLast());
            }
        });

        // at initialize() time the scene/stage don't exist yet (see MainApplication / reloadShell), so the
        // title for the very first navigation event is applied once the scene is attached to its window
        borderPane.sceneProperty().addListener((_, _, newScene) -> {
            if (newScene != null) {
                listenerManager.listen(newScene.windowProperty(), (_, _, _) -> updateCurrentStageTitle());
                updateCurrentStageTitle();
            }
        });

        backwardButton.setOnContextMenuRequested(event -> showNavigationHistoryMenu(backwardButton, event, true));
        forwardButton.setOnContextMenuRequested(event -> showNavigationHistoryMenu(forwardButton, event, false));
        backwardButton.disableProperty().bind(Bindings.size(mainModel.getNavigationHistory().getPast()).lessThanOrEqualTo(1));
        forwardButton.disableProperty().bind(Bindings.isEmpty(mainModel.getNavigationHistory().getFuture()));

        if ("fr".equals(Locale.getDefault().getLanguage())) {
            languageFrenchItem.setSelected(true);
        } else {
            languageEnglishItem.setSelected(true);
        }
        buildThemeMenu();

        NavigationEvent current = mainModel.getNavigationHistory().currentEventProperty().getValue();
        if (current == null) {
            // first launch: no navigation history yet, default initial view
            onNetworks();
        } else {
            // reload after a language change: re-resolve the current view's FXML under the new bundle
            onNavigationEvent(current);
        }
    }

    // the network navigating to event selects, or null if it keeps the selected one. A network state (networks view)
    // selects its network as asked; an equipment or container state holds the equipment's own network: within the
    // selected root network, the selection stays where the user put it - a root network, which shows its subnetworks'
    // equipment too, or a subnetwork - except to show equipment held by the root network (e.g. a tie line between
    // two subnetworks), only shown with the root network selected, or by another subnetwork. A root network selected
    // that way, not asked by the user, is left again for the subnetwork of the next equipment navigated to.
    private Network networkToSelect(NavigationEvent event) {
        if (event.state() == null || event.state().getSelectedNetwork() == null) {
            return null;
        }
        Network target = event.state().getSelectedNetwork();
        Network selected = mainModel.getNetwork();
        if (event.state().getClass() == NetworkNavigationState.class || selected == null || selected.getNetwork() != target.getNetwork()) {
            return target;
        }
        if (selected == target) {
            return null;
        }
        boolean rootSelected = selected == selected.getNetwork();
        if (rootSelected) {
            return selected == implicitlySelectedRoot ? target : null;
        }
        return target;
    }

    private void updateRecentStudiesMenu() {
        List<Path> files = mainModel.getRecentStudies().getFiles();
        recentStudiesMenu.setDisable(files.isEmpty());
        List<MenuItem> items = new ArrayList<>();
        for (Path file : files) {
            // a CustomMenuItem for the tooltip, a plain MenuItem having none, clickable on its whole row
            CustomMenuItem item = FullRowMenuItems.create(file.getFileName().toString(), null);
            FullRowMenuItems.label(item).setTooltip(new Tooltip(file.toString()));
            item.setOnAction(_ -> StudyCommands.loadRecent(borderPane.getScene().getWindow(), sceneModel, file));
            items.add(item);
        }
        items.add(new SeparatorMenuItem());
        MenuItem clear = new MenuItem(Messages.get("main.menu.file.recentStudies.clear"));
        clear.setOnAction(_ -> mainModel.getRecentStudies().clear());
        items.add(clear);
        recentStudiesMenu.getItems().setAll(items);
    }

    private void updateWindowsMenu() {
        if (separateWindows.getOpenWindows().isEmpty()) {
            MenuItem none = new MenuItem(Messages.get("main.menu.windows.none"));
            none.setDisable(true);
            windowsMenu.getItems().setAll(none);
        } else {
            windowsMenu.getItems().setAll(separateWindows.getOpenWindows().stream().map(this::windowMenu).toList());
        }
    }

    private Menu windowMenu(SeparateWindows.DetachedWindow window) {
        Menu menu = new Menu(window.getName());
        menu.setMnemonicParsing(false);
        MenuItem show = new MenuItem(Messages.get("main.menu.windows.show"));
        show.setOnAction(_ -> window.show());
        MenuItem rename = new MenuItem(Messages.get("main.menu.windows.rename"));
        rename.setOnAction(_ -> renameWindow(window));
        menu.getItems().addAll(show, rename, new SeparatorMenuItem());
        List<String> tabTitles = window.getTabTitles();
        for (int i = 0; i < tabTitles.size(); i++) {
            int index = i;
            MenuItem tab = new MenuItem(tabTitles.get(i));
            tab.setMnemonicParsing(false);
            tab.setOnAction(_ -> window.showTab(index));
            menu.getItems().add(tab);
        }
        return menu;
    }

    private void renameWindow(SeparateWindows.DetachedWindow window) {
        TextInputDialog dialog = new TextInputDialog(window.getName());
        dialog.initOwner(borderPane.getScene().getWindow());
        dialog.setTitle(Messages.get("main.menu.windows.rename.title"));
        dialog.setHeaderText(null);
        dialog.setContentText(Messages.get("main.menu.windows.rename.name"));
        dialog.showAndWait().ifPresent(window::rename);
    }

    private void onNavigationEvent(NavigationEvent newValue) {
        Objects.requireNonNull(newValue);
        Network target = networkToSelect(newValue);
        if (target != null) {
            Network previous = mainModel.getNetwork();
            this.mainModel.setNetwork(target);
            // a root network selected to show its own equipment, from one of its subnetworks
            boolean implicitRoot = target == target.getNetwork() && newValue.state().getClass() != NetworkNavigationState.class
                    && previous != null && previous != target && previous.getNetwork() == target;
            implicitlySelectedRoot = implicitRoot ? target : null;
        }
        if (currentPage == null || currentPage.type() != newValue.navigationType()) {
            disposeCurrentPage();
            currentPage = Pages.load(newValue.navigationType(), sceneModel);
            addOpenButton(currentPage);
            borderPane.setCenter(currentPage.root());
        }
        currentPage.show(newValue.state());
    }

    // networks and substations views have none, or their own
    private void addOpenButton(Pages.LoadedPage page) {
        switch (page.type()) {
            case NETWORKS, SUBSTATIONS -> { }
            case LOGS -> separateWindows.addOpenButton(page.root(), this::detachLogs);
            case REPORTS -> separateWindows.addOpenButton(page.root(), this::detachReports);
            case PARAMETERS -> separateWindows.addOpenButton(page.root(), this::detachParameters);
            default -> separateWindows.addOpenButton(page.root(), () -> detachSceneView(page.type()));
        }
    }

    private void updateCurrentStageTitle() {
        NavigationEvent current = mainModel.getNavigationHistory().currentEventProperty().getValue();
        if (current != null) {
            updateStageTitle(current);
        }
    }

    private void updateStageTitle(NavigationEvent event) {
        Scene scene = borderPane.getScene();
        if (scene == null) {
            return;
        }
        Stage stage = (Stage) scene.getWindow();
        if (stage != null) {
            stage.setTitle(MainModel.APP_TITLE + " - " + event.describe());
        }
    }

    private NotificationOverlay notificationOverlay() {
        // Created lazily: at initialize() time the scene/stage don't exist yet (see MainApplication).
        if (notificationOverlay == null) {
            notificationOverlay = new NotificationOverlay(borderPane.getScene().getWindow(), mainModel.getNotificationsModel()::remove);
        }
        return notificationOverlay;
    }

    private void disposeCurrentPage() {
        if (currentPage != null) {
            currentPage.controller().dispose();
        }
    }

    public void onNetworks() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORKS, NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onSubstations() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.SUBSTATIONS, ContainerNavigationState.createNoContainer(mainModel.getNetwork())));
    }

    public void onMap() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.MAP, NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onContingencies() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.CONTINGENCIES, NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onLimitScalings() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LIMIT_SCALINGS, NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onSensitivityFactors() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.SENSITIVITY_FACTORS, NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onCrac() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.CRAC, NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onParameters() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.PARAMETERS));
    }

    private void initParametersMenu() {
        int index = 0;
        for (List<String> group : ParametersController.tabTitleGroups()) {
            if (!parametersButton.getItems().isEmpty()) {
                parametersButton.getItems().add(new SeparatorMenuItem());
            }
            for (String title : group) {
                addParametersMenuItem(title, index++);
            }
        }
    }

    private void addParametersMenuItem(String title, int index) {
        // a node to drag, which a plain MenuItem doesn't expose
        CustomMenuItem item = FullRowMenuItems.create(title, null);
        Label label = FullRowMenuItems.label(item);
        item.setOnAction(_ -> {
            onParameters();
            if (currentPage.controller() instanceof ParametersController parameters) {
                parameters.selectTab(index);
            }
        });
        parametersButton.getItems().add(item);
        separateWindows.addDragToOpen(label, PARAMETERS_WINDOW, this::detachParameters, () -> {
            parametersButton.hide();
            if (separateWindows.controller(PARAMETERS_WINDOW).orElse(null) instanceof ParametersController parameters) {
                parameters.selectTab(index);
            }
        });
    }

    private record MenuView(NavigationType type, String labelKey, String iconLiteral, String windowKey, Runnable open, Runnable detach) {
    }

    /**
     * Fills a split button's menu with views; the button itself opens, or is dragged to open, the last one used.
     */
    private void initLastUsedViewButton(SplitMenuButton button, List<MenuView> views) {
        ObjectProperty<MenuView> lastUsed = new SimpleObjectProperty<>(views.getFirst());
        // from the history: a language reload replaces this controller
        mainModel.getNavigationHistory().getPast().reversed().stream()
                .flatMap(event -> views.stream().filter(view -> view.type() == event.navigationType()))
                .findFirst()
                .ifPresent(lastUsed::set);
        listenerManager.listen(mainModel.getNavigationHistory().currentEventProperty(), (_, _, event) -> {
            if (event != null) {
                views.stream().filter(view -> view.type() == event.navigationType()).findFirst().ifPresent(lastUsed::set);
            }
        });
        Tooltip tooltip = new Tooltip();
        button.setTooltip(tooltip);
        lastUsed.subscribe(view -> {
            button.setGraphic(new FontIcon(view.iconLiteral()));
            tooltip.setText(Messages.get(view.labelKey()));
        });
        button.setOnAction(_ -> lastUsed.get().open().run());
        separateWindows.addDragToOpen(button, () -> lastUsed.get().windowKey(), () -> lastUsed.get().detach().run());
        for (MenuView view : views) {
            // a node to drag, which a plain MenuItem doesn't expose
            CustomMenuItem item = FullRowMenuItems.create(Messages.get(view.labelKey()), new FontIcon(view.iconLiteral()));
            Label label = FullRowMenuItems.label(item);
            item.setOnAction(_ -> view.open().run());
            button.getItems().add(item);
            separateWindows.addDragToOpen(label, view.windowKey(), view.detach(), () -> {
                button.hide();
                lastUsed.set(view);
            });
        }
    }

    private void detachParameters() {
        separateWindows.openSingleInstance(PARAMETERS_WINDOW, () -> Messages.get("desktop.common.parameters"), scene -> {
            SeparateWindows.View view = pageFactory(NavigationType.PARAMETERS).apply(scene);
            return new SeparateWindows.View(view.root(), view.controller(), 1000, 700);
        });
    }

    private void detachLogs() {
        separateWindows.openSingleInstance(LOGS_WINDOW, () -> NavigationEvent.create(NavigationType.LOGS).describe(),
                pageFactory(NavigationType.LOGS));
    }

    private void detachReports() {
        separateWindows.openSingleInstance(REPORTS_WINDOW, () -> NavigationEvent.create(NavigationType.REPORTS).describe(),
                pageFactory(NavigationType.REPORTS));
    }

    public void onLogs() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.LOGS));
    }

    public void onSubstationsTable() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_SUBSTATIONS, SubstationNavigationState.createNoSubstation(mainModel.getNetwork())));
    }

    public void onVoltageLevelsTable() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_VOLTAGE_LEVELS, VoltageLevelNavigationState.createNoVoltageLevel(mainModel.getNetwork())));
    }

    public void onBusbarSectionsTable() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_BUSBAR_SECTIONS,
                BusbarSectionNavigationState.createNoBusbarSection(mainModel.getNetwork())));
    }

    public void onBusesBusView() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_BUSES_BUS_VIEW, BusNavigationState.createNoBus(mainModel.getNetwork())));
    }

    public void onBusesBusBreakerView() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW));
    }

    public void onGenerators() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_GENERATORS, GeneratorNavigationState.createNoGenerator(mainModel.getNetwork())));
    }

    public void onBatteries() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_BATTERIES, BatteryNavigationState.createNoBattery(mainModel.getNetwork())));
    }

    public void onShuntCompensators() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_SHUNT_COMPENSATORS,
                ShuntCompensatorNavigationState.createNoShuntCompensator(mainModel.getNetwork())));
    }

    public void onStaticVarCompensators() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_STATIC_VAR_COMPENSATORS,
                StaticVarCompensatorNavigationState.createNoStaticVarCompensator(mainModel.getNetwork())));
    }

    public void onVscConverterStations() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_VSC_CONVERTER_STATIONS,
                VscConverterStationNavigationState.createNoVscConverterStation(mainModel.getNetwork())));
    }

    public void onLccConverterStations() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_LCC_CONVERTER_STATIONS,
                LccConverterStationNavigationState.createNoLccConverterStation(mainModel.getNetwork())));
    }

    public void onLoads() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_LOADS, LoadNavigationState.createNoLoad(mainModel.getNetwork())));
    }

    public void onLines() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_LINES, LineNavigationState.createNoLine(mainModel.getNetwork())));
    }

    public void onTransformers() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_TRANSFORMERS, TransformerNavigationState.createNoTransformer(mainModel.getNetwork())));
    }

    public void onTieLines() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_TIE_LINES, TieLineNavigationState.createNoTieLine(mainModel.getNetwork())));
    }

    public void onBoundaryLines() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_BOUNDARY_LINES, BoundaryLineNavigationState.createNoBoundaryLine(mainModel.getNetwork())));
    }

    public void onHvdcLines() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_HVDC_LINES, HvdcLineNavigationState.createNoHvdcLine(mainModel.getNetwork())));
    }

    public void onGrounds() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_GROUNDS, GroundNavigationState.createNoGround(mainModel.getNetwork())));
    }

    public void onAreas() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_AREAS, AreaNavigationState.createNoArea(mainModel.getNetwork())));
    }

    public void onOverloadManagementSystems() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_OVERLOAD_MANAGEMENT_SYSTEMS,
                OverloadManagementSystemNavigationState.createNoOverloadManagementSystem(mainModel.getNetwork())));
    }

    public void onVoltageAngleLimits() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_VOLTAGE_ANGLE_LIMITS,
                NetworkNavigationState.create(mainModel.getNetwork())));
    }

    public void onComponents() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_COMPONENTS));
    }

    public void onSecurityAnalysisResults() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS));
    }

    @FXML
    public void onSensitivityAnalysisResults() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS));
    }

    @FXML
    public void onRaoResults() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_RAO_RESULTS));
    }

    public void onViolations() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.NETWORK_TABLE_VIOLATIONS));
    }

    public void onReports() {
        mainModel.getNavigationHistory().navigate(NavigationEvent.create(NavigationType.REPORTS));
    }

    public void onNotifications() {
        mainModel.getNotificationsModel().setPanelOpen(notificationsButton.isSelected());
        borderPane.setRight(notificationsButton.isSelected() ? notificationsView : null);
    }

    public void onNavigateBackward() {
        mainModel.getNavigationHistory().navigateBackward();
    }

    public void onNavigateForward() {
        mainModel.getNavigationHistory().navigateForward();
    }

    private void showNavigationHistoryMenu(Button anchor, ContextMenuEvent event, boolean backward) {
        var events = backward ? mainModel.getNavigationHistory().getPast() : mainModel.getNavigationHistory().getFuture();
        int lastIndex = backward ? events.size() - 2 : events.size() - 1;
        if (lastIndex < 0) {
            return;
        }
        ContextMenu contextMenu = new ContextMenu();
        for (int i = lastIndex; i >= 0; i--) {
            int index = i;
            MenuItem item = new MenuItem(events.get(i).describe());
            item.setOnAction(_ -> {
                if (backward) {
                    mainModel.getNavigationHistory().navigateBackwardToIndex(index);
                } else {
                    mainModel.getNavigationHistory().navigateForwardToIndex(index);
                }
            });
            contextMenu.getItems().add(item);
        }
        contextMenu.show(anchor, event.getScreenX(), event.getScreenY());
    }
}
