/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.contingency.violations.LimitViolationType;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.powsybldesktop.core.NetworkStudy;
import com.powsybl.powsybldesktop.limitscaling.LimitScalings;
import com.powsybl.powsybldesktop.parameters.GuiParameters;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.form.TableColumnSupport;
import com.powsybl.powsybldesktop.ui.network.limits.OperationalLimitsPane;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SceneView;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.violations.FlowViolation;
import com.powsybl.powsybldesktop.violations.Loading;
import com.powsybl.powsybldesktop.violations.ViolationTexts;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.util.StringConverter;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The page of an equipment's flow violations: all of them, most severe first (the one its loading shows marked), in the
 * network's present state, or in states of the security analysis results, then its limits ({@link OperationalLimitsPane})
 * with the violated groups and crossed limits highlighted.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class FlowViolationsController extends AbstractDisposableController implements SceneView {

    @FXML
    Label titleLabel;
    @FXML
    StackPane violationsHost;
    @FXML
    ScrollPane limitsScrollPane;

    private SceneModel sceneModel;
    private Runnable refresh = () -> { };

    /**
     * A flow violation of the network state named {@code state}, null for the network's own state.
     */
    record Entry(String state, FlowViolation violation) {
    }

    @Override
    public void setSceneModel(SceneModel sceneModel) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        // another load flow or security analysis, limits edited
        listenerManager.listen(sceneModel.getMainModel().updateProperty(), (_, _, _) -> refresh.run());
        // for the decimal places
        listenerManager.listen(sceneModel.getMainModel().getParametersModel().guiParametersRevisionProperty(), (_, _, _) -> refresh.run());
    }

    /**
     * The violations of the network's own state, along its sides' present values.
     */
    public void show(Identifiable<?> equipment) {
        show(equipment, study -> {
            List<FlowViolation> violations = study.getViolations().getFlowViolations(equipment.getId());
            show(equipment, violations.stream().map(violation -> new Entry(null, violation)).toList(),
                    violations.stream().min(FlowViolation.SEVERITY).orElse(null), true,
                    List.of(new OperationalLimitsPane.ScaledLimits(null, LimitScalings.limitsComputer(study.getEnabledLimitScalings()))));
        });
    }

    /**
     * The violations of every state of the security analysis results.
     */
    public void showAllStates(Identifiable<?> equipment) {
        show(equipment, study -> showStates(equipment, study, _ -> true, _ -> true));
    }

    /**
     * The violations after {@code contingencyId}, along those before it, or only the latter if null, in the security
     * analysis results.
     */
    public void showState(Identifiable<?> equipment, String contingencyId) {
        show(equipment, study -> showStates(equipment, study,
                state -> state.preContingency() || state.contingencyId().equals(contingencyId),
                state -> Objects.equals(state.contingencyId(), contingencyId)));
    }

    private void show(Identifiable<?> equipment, Consumer<NetworkStudy> show) {
        refresh = () -> {
            NetworkStudy study = sceneModel.getMainModel().getStudy(equipment.getNetwork());
            // closed, the tab about to show another page
            if (study != null) {
                show.accept(study);
            }
        };
        refresh.run();
    }

    // The network's present values aren't shown, as they are its own state's. The limits are shown scaled as in each
    // state. worst: the states the most severe violation is looked up in.
    private void showStates(Identifiable<?> equipment, NetworkStudy study, Predicate<SecurityAnalysisResultsController.State> shown,
                            Predicate<SecurityAnalysisResultsController.State> worst) {
        List<SecurityAnalysisResultsController.ContingencyFlowRow> rows = SecurityAnalysisResultsController.flowRows(study, equipment, shown);
        List<Entry> entries = rows.stream()
                .flatMap(row -> row.violations().stream().map(violation -> new Entry(row.state().name(), violation))).toList();
        show(equipment, entries,
                rows.stream().filter(row -> worst.test(row.state())).map(SecurityAnalysisResultsController.ContingencyFlowRow::worst)
                        .min(FlowViolation.SEVERITY).orElse(null),
                false,
                rows.stream().map(row -> new OperationalLimitsPane.ScaledLimits(row.state().name(),
                        SecurityAnalysisResultsController.limitsComputer(row.state(), study.getSecurityAnalysisLimitScalings()))).toList());
    }

    private void show(Identifiable<?> equipment, List<Entry> entries, FlowViolation worst, boolean presentValues,
                      List<OperationalLimitsPane.ScaledLimits> scaledLimits) {
        // read fresh: a parameters reset/import replaces the instance
        GuiParameters guiParameters = sceneModel.getMainModel().getParametersModel().getGuiParameters();
        titleLabel.setText(Messages.get("violations.title", equipment.getNameOrId()));
        violationsHost.getChildren().setAll(violationsTable(entries, worst, guiParameters));
        OperationalLimitsPane limitsPane = new OperationalLimitsPane(guiParameters);
        limitsPane.setEquipment(equipment, entries.stream().map(Entry::violation).toList(), presentValues, scaledLimits);
        limitsPane.setPadding(new Insets(4));
        limitsScrollPane.setContent(limitsPane);
    }

    static TableView<Entry> violationsTable(List<Entry> entries, FlowViolation worst, GuiParameters guiParameters) {
        TableView<Entry> table = new TableView<>();
        table.setEditable(false);
        table.setPlaceholder(new Label(Messages.get("violations.none")));
        // marks the violation the equipment's loading shows, also once sorted by another column
        TableColumn<Entry, FlowViolation> worstColumn = new TableColumn<>();
        worstColumn.setSortable(false);
        worstColumn.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().violation()));
        worstColumn.setCellFactory(_ -> new TableCell<>() {
            @Override
            protected void updateItem(FlowViolation violation, boolean empty) {
                super.updateItem(violation, empty);
                if (!empty && violation == worst) {
                    FontIcon icon = new FontIcon("mdi2s-star");
                    icon.getStyleClass().add("alert-icon");
                    setGraphic(icon);
                    setTooltip(new Tooltip(Messages.get("violations.worst")));
                } else {
                    setGraphic(null);
                    setTooltip(null);
                }
            }
        });
        worstColumn.setPrefWidth(30);
        table.setRowFactory(_ -> new TableRow<>() {
            @Override
            protected void updateItem(Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                getStyleClass().remove("worst-violation");
                if (!empty && entry != null && entry.violation() == worst) {
                    getStyleClass().add("worst-violation");
                }
            }
        });
        TableColumn<Entry, String> stateColumn = new TableColumn<>(Messages.get("securityAnalysisResults.column.contingency"));
        TableColumnSupport.configureNullableColumn(stateColumn, Entry::state);
        stateColumn.setPrefWidth(150);
        stateColumn.setVisible(entries.stream().anyMatch(entry -> entry.state() != null));
        TableColumn<Entry, Integer> sideColumn = new TableColumn<>(Messages.get("desktop.common.column.side"));
        TableColumnSupport.configureNullableIntColumn(sideColumn, e -> e.violation().violation().getSide() == null ? null : e.violation().violation().getSide().getNum());
        TableColumn<Entry, String> limitTypeColumn = new TableColumn<>(Messages.get("securityAnalysisResults.column.limitType"));
        TableColumnSupport.configureNullableColumn(limitTypeColumn, e -> ViolationTexts.limitViolationTypeText(e.violation().violation().getLimitType()));
        TableColumn<Entry, String> groupColumn = new TableColumn<>(Messages.get("securityAnalysisResults.column.operationalLimitsGroupId"));
        TableColumnSupport.configureNullableColumn(groupColumn, e -> e.violation().violation().getOperationalLimitsGroupId());
        TableColumn<Entry, String> limitNameColumn = new TableColumn<>(Messages.get("securityAnalysisResults.column.limitName"));
        TableColumnSupport.configureNullableColumn(limitNameColumn, e -> e.violation().violation().getLimitName());
        TableColumn<Entry, String> durationColumn = new TableColumn<>(Messages.get("securityAnalysisResults.column.acceptableDuration"));
        TableColumnSupport.configureNullableColumn(durationColumn, e -> ViolationTexts.acceptableDurationText(e.violation().violation().getAcceptableDuration()));
        TableColumn<Entry, Double> valueColumn = new TableColumn<>(Messages.get("securityAnalysisResults.column.value"));
        TableColumnSupport.configureNullableDoubleColumn(valueColumn, e -> e.violation().violation().getValue(), e -> format(e.violation(), guiParameters));
        TableColumn<Entry, Double> permanentLimitColumn = new TableColumn<>(Messages.get("violations.column.permanentLimit"));
        TableColumnSupport.configureNullableDoubleColumn(permanentLimitColumn, e -> e.violation().permanentLimit(), e -> format(e.violation(), guiParameters));
        TableColumn<Entry, Loading> loadingColumn = new TableColumn<>(Messages.get("desktop.common.column.loading"));
        TableColumnSupport.configureLoadingColumn(loadingColumn, e -> Loading.of(e.violation()), () -> guiParameters, null);
        loadingColumn.setPrefWidth(190);
        table.getColumns().addAll(List.of(worstColumn, stateColumn, sideColumn, limitTypeColumn, groupColumn, limitNameColumn, durationColumn,
                valueColumn, permanentLimitColumn, loadingColumn));
        table.getItems().setAll(entries.stream().sorted(Comparator.comparing(Entry::violation, FlowViolation.SEVERITY)).toList());
        table.setPrefHeight((Math.max(entries.size(), 1) + 1.5) * 28);
        table.setMinHeight(table.getPrefHeight());
        return table;
    }

    static StringConverter<Double> format(FlowViolation violation, GuiParameters guiParameters) {
        return TableColumnSupport.doubleFormat(() -> guiParameters, violation.violation().getLimitType() == LimitViolationType.CURRENT
                ? GuiParameters.Quantity.CURRENT : GuiParameters.Quantity.POWER);
    }
}
