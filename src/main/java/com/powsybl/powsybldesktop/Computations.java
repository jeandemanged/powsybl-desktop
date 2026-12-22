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
import com.powsybl.loadflow.LoadFlowParameters;
import com.powsybl.loadflow.LoadFlowResult;
import com.powsybl.openrao.commons.PhysicalParameter;
import com.powsybl.openrao.data.crac.api.Crac;
import com.powsybl.openrao.data.raoresult.api.ComputationStatus;
import com.powsybl.openrao.data.raoresult.api.RaoResult;
import com.powsybl.openrao.raoapi.parameters.RaoParameters;
import com.powsybl.powsybldesktop.core.AbstractNetworkTask;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkStudy;
import com.powsybl.powsybldesktop.limitscaling.OlfLimitScalingSupport;
import com.powsybl.powsybldesktop.loadflow.LoadFlowConvergence;
import com.powsybl.powsybldesktop.loadflow.LoadFlowResultAndReport;
import com.powsybl.powsybldesktop.loadflow.LoadFlowRun;
import com.powsybl.powsybldesktop.navigation.*;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.notification.NotificationAction;
import com.powsybl.powsybldesktop.parameters.ParametersModel;
import com.powsybl.powsybldesktop.rao.RaoFailedException;
import com.powsybl.powsybldesktop.rao.RaoParametersSupport;
import com.powsybl.powsybldesktop.rao.RaoResultAndReport;
import com.powsybl.powsybldesktop.rao.RaoResults;
import com.powsybl.powsybldesktop.rao.RaoRun;
import com.powsybl.powsybldesktop.security.SecurityAnalysisResultAndReport;
import com.powsybl.powsybldesktop.security.SecurityAnalysisRun;
import com.powsybl.powsybldesktop.sensitivity.SensitivityAnalysisResultAndReport;
import com.powsybl.powsybldesktop.sensitivity.SensitivityAnalysisRun;
import com.powsybl.powsybldesktop.sensitivity.SensitivityFactorMatrix;
import com.powsybl.powsybldesktop.sensitivity.SensitivityResultRows;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.security.SecurityAnalysisParameters;
import com.powsybl.security.limitscaling.LimitScaling;
import com.powsybl.sensitivity.SensitivityAnalysisParameters;
import com.powsybl.sensitivity.SensitivityVariableSet;
import javafx.application.Platform;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The computations of the Run menu, on the network of a tab: each runs in the background, its outcome told by a
 * notification leading to its results.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class Computations {
    private static final Logger LOGGER = LoggerFactory.getLogger(Computations.class);

    private final SceneModel sceneModel;
    private final MainModel mainModel;
    private final NetworkJobs networkJobs;
    private final Window owner;

    Computations(SceneModel sceneModel, NetworkJobs networkJobs, Window owner) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        this.mainModel = sceneModel.getMainModel();
        this.networkJobs = Objects.requireNonNull(networkJobs);
        this.owner = owner;
    }

    void runLoadFlow() {
        Network selectedNetwork = sceneModel.getNetwork();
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
                networkJobs.computeViolations(network);
            }
            mainModel.addReport(loadFlowResultAndReport.reportNode());
            mainModel.getNotificationsModel().replace(runningNotification,
                    loadFlowOutcome(network, runningNotification.startTimestamp(), loadFlowResultAndReport));
        });

        loadFlowService.setOnFailed(event -> {
            Throwable exception = event.getSource().getException();
            LOGGER.error(exception.toString(), exception);

            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", target ->
                sceneModel.open(sceneModel.routes().page(Page.LOGS), target));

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
    private Notification loadFlowOutcome(Network network, Instant start, LoadFlowResultAndReport loadFlowResultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", target ->
                sceneModel.open(resultsRoute(Page.NETWORK_TABLE_COMPONENTS, network), target));
        NotificationAction viewReportAction = new NotificationAction("main.report.viewReport", target ->
                sceneModel.open(sceneModel.routes().report(loadFlowResultAndReport.reportNode()), target));
        return switch (LoadFlowConvergence.of(loadFlowResultAndReport.loadFlowResult())) {
            case CONVERGED -> Notification.createSuccess(start, "main.loadFlow.completed", viewResultsAction, viewReportAction);
            case PARTIALLY_CONVERGED -> Notification.createPartialSuccess(start, "main.loadFlow.partiallyConverged", viewResultsAction, viewReportAction);
            case NOT_CONVERGED -> Notification.createError(start, "main.loadFlow.notConverged", viewResultsAction, viewReportAction);
        };
    }

    void runSecurityAnalysis() {
        Network selectedNetwork = sceneModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // same rationale as runLoadFlow: never run on a subnetwork, only on its root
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
                    securityAnalysisOutcome(network, runningNotification.startTimestamp(), securityAnalysisResultAndReport));
        });

        securityAnalysisService.setOnFailed(event -> {
            run.restoreVariantAccess();
            Throwable exception = event.getSource().getException();
            LOGGER.error(exception.toString(), exception);

            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", target ->
                sceneModel.open(sceneModel.routes().page(Page.LOGS), target));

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
            alert.initOwner(owner);
            alert.setHeaderText(null);
            alert.showAndWait();
            return false;
        }
        if (notApplied.isEmpty()) {
            return true;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, Messages.get("main.securityAnalysis.limitScalingsNotApplied", String.join("\n", notApplied)),
                ButtonType.YES, ButtonType.NO);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }

    // completing without exception doesn't mean the base case converged - without it, no contingency was simulated
    private Notification securityAnalysisOutcome(Network network, Instant start, SecurityAnalysisResultAndReport securityAnalysisResultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", target ->
                sceneModel.open(resultsRoute(Page.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS, network), target));
        NotificationAction viewReportAction = new NotificationAction("main.report.viewReport", target ->
                sceneModel.open(sceneModel.routes().report(securityAnalysisResultAndReport.reportNode()), target));
        if (securityAnalysisResultAndReport.securityAnalysisResult().getPreContingencyResult().getStatus()
                != LoadFlowResult.ComponentResult.Status.CONVERGED) {
            return Notification.createError(start, "main.securityAnalysis.preContingencyNotConverged", viewResultsAction, viewReportAction);
        }
        return Notification.createSuccess(start, "main.securityAnalysis.completed", viewResultsAction, viewReportAction);
    }

    void runSensitivityAnalysis() {
        Network selectedNetwork = sceneModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // same rationale as runLoadFlow: never run on a subnetwork, only on its root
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
                    sensitivityAnalysisOutcome(network, runningNotification.startTimestamp(), resultAndReport));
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

            NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", target ->
                sceneModel.open(sceneModel.routes().page(Page.LOGS), target));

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
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    // a failed base case throws (the run fails); a failed contingency has no values
    private Notification sensitivityAnalysisOutcome(Network network, Instant start, SensitivityAnalysisResultAndReport resultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", target ->
                sceneModel.open(resultsRoute(Page.NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS, network), target));
        NotificationAction viewReportAction = new NotificationAction("main.report.viewReport", target ->
                sceneModel.open(sceneModel.routes().report(resultAndReport.reportNode()), target));
        long failed = resultAndReport.sensitivityAnalysisResult().getStateStatuses().stream()
                .filter(status -> SensitivityResultRows.status(status) == SensitivityResultRows.Status.FAILURE)
                .count();
        if (failed > 0) {
            return Notification.createPartialSuccess(start, "main.sensitivityAnalysis.contingenciesFailed", viewResultsAction, viewReportAction)
                    .withMessageArgs(failed);
        }
        return Notification.createSuccess(start, "main.sensitivityAnalysis.completed", viewResultsAction, viewReportAction);
    }

    void runRao() {
        Network selectedNetwork = sceneModel.getNetwork();
        if (selectedNetwork == null) {
            return;
        }
        // same rationale as runLoadFlow: never run on a subnetwork, only on its root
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
            mainModel.getNotificationsModel().replace(runningNotification, raoOutcome(network, runningNotification.startTimestamp(), resultAndReport));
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
        NotificationAction viewLogsAction = new NotificationAction("main.viewLogs", target ->
                sceneModel.open(sceneModel.routes().page(Page.LOGS), target));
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
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private NotificationAction viewReportAction(ReportNode reportNode) {
        return new NotificationAction("main.report.viewReport", target ->
                sceneModel.open(sceneModel.routes().report(reportNode), target));
    }

    // OpenRAO's result tells whether the flows are secure only (CASTOR doesn't implement the angle and voltage checks)
    private Notification raoOutcome(Network network, Instant start, RaoResultAndReport resultAndReport) {
        NotificationAction viewResultsAction = new NotificationAction("desktop.common.action.viewResults", target ->
                sceneModel.open(resultsRoute(Page.NETWORK_TABLE_RAO_RESULTS, network), target));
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

    // on the tab's subnetwork if it still shows one of this network, whose results are the same
    private Route resultsRoute(Page page, Network network) {
        if (!mainModel.getNetworks().contains(network)) {
            return sceneModel.routes().page(Page.NETWORKS, sceneModel.getNetwork());
        }
        Network shown = sceneModel.getNetwork();
        return sceneModel.routes().page(page, shown != null && shown.getNetwork() == network ? shown : network);
    }
}
