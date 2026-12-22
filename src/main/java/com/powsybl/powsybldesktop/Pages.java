/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.navigation.AreaNavigationState;
import com.powsybl.powsybldesktop.navigation.BatteryNavigationState;
import com.powsybl.powsybldesktop.navigation.BoundaryLineNavigationState;
import com.powsybl.powsybldesktop.navigation.BusNavigationState;
import com.powsybl.powsybldesktop.navigation.BusbarSectionNavigationState;
import com.powsybl.powsybldesktop.navigation.ContainerNavigationState;
import com.powsybl.powsybldesktop.navigation.GeneratorNavigationState;
import com.powsybl.powsybldesktop.navigation.GroundNavigationState;
import com.powsybl.powsybldesktop.navigation.HvdcLineNavigationState;
import com.powsybl.powsybldesktop.navigation.LccConverterStationNavigationState;
import com.powsybl.powsybldesktop.navigation.LineNavigationState;
import com.powsybl.powsybldesktop.navigation.LoadNavigationState;
import com.powsybl.powsybldesktop.navigation.NavigationState;
import com.powsybl.powsybldesktop.navigation.NavigationType;
import com.powsybl.powsybldesktop.navigation.OverloadManagementSystemNavigationState;
import com.powsybl.powsybldesktop.navigation.ReportNavigationState;
import com.powsybl.powsybldesktop.navigation.ShuntCompensatorNavigationState;
import com.powsybl.powsybldesktop.navigation.StaticVarCompensatorNavigationState;
import com.powsybl.powsybldesktop.navigation.SubstationNavigationState;
import com.powsybl.powsybldesktop.navigation.TieLineNavigationState;
import com.powsybl.powsybldesktop.navigation.TransformerNavigationState;
import com.powsybl.powsybldesktop.navigation.VoltageLevelNavigationState;
import com.powsybl.powsybldesktop.navigation.VscConverterStationNavigationState;
import com.powsybl.powsybldesktop.ui.DisposableController;
import com.powsybl.powsybldesktop.ui.logs.LogsViewController;
import com.powsybl.powsybldesktop.ui.network.NetworksController;
import com.powsybl.powsybldesktop.ui.network.SubstationsController;
import com.powsybl.powsybldesktop.ui.network.tables.AreasController;
import com.powsybl.powsybldesktop.ui.network.tables.BatteriesController;
import com.powsybl.powsybldesktop.ui.network.tables.BoundaryLinesController;
import com.powsybl.powsybldesktop.ui.network.tables.BusbarSectionsController;
import com.powsybl.powsybldesktop.ui.network.tables.BusesBusBreakerViewController;
import com.powsybl.powsybldesktop.ui.network.tables.BusesBusViewController;
import com.powsybl.powsybldesktop.ui.network.tables.GeneratorsController;
import com.powsybl.powsybldesktop.ui.network.tables.GroundsController;
import com.powsybl.powsybldesktop.ui.network.tables.HvdcLinesController;
import com.powsybl.powsybldesktop.ui.network.tables.LccConverterStationsController;
import com.powsybl.powsybldesktop.ui.network.tables.LinesController;
import com.powsybl.powsybldesktop.ui.network.tables.LoadsController;
import com.powsybl.powsybldesktop.ui.network.tables.OverloadManagementSystemsController;
import com.powsybl.powsybldesktop.ui.network.tables.ShuntCompensatorsController;
import com.powsybl.powsybldesktop.ui.network.tables.StaticVarCompensatorsController;
import com.powsybl.powsybldesktop.ui.network.tables.SubstationsTableController;
import com.powsybl.powsybldesktop.ui.network.tables.TieLinesController;
import com.powsybl.powsybldesktop.ui.network.tables.TransformersController;
import com.powsybl.powsybldesktop.ui.network.tables.VoltageLevelsController;
import com.powsybl.powsybldesktop.ui.network.tables.VscConverterStationsController;
import com.powsybl.powsybldesktop.ui.parameters.ParametersController;
import com.powsybl.powsybldesktop.ui.report.ReportsController;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SceneView;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The page of each {@link NavigationType}: its FXML view, how its controller is set up and how it shows a navigation
 * state. The only place knowing every view.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class Pages {

    private static final Map<NavigationType, Page<?>> PAGES = new EnumMap<>(NavigationType.class);

    static {
        register(NavigationType.NETWORKS, "ui/network/networks-view.fxml", NetworksController::setSceneModel,
                (controller, state) -> controller.navigateTo(state == null ? null : state.getSelectedNetwork()));
        register(NavigationType.SUBSTATIONS, "ui/network/substations-view.fxml", SubstationsController::setSceneModel, (controller, state) -> {
            if (state instanceof ContainerNavigationState container) {
                controller.navigateTo(container.getContainer(), container.getTab(), container.getEquipment());
            } else {
                controller.navigateTo(null);
            }
        });
        register(NavigationType.LOGS, "ui/logs/logs-view.fxml", (LogsViewController controller, SceneModel sceneModel) ->
                controller.setModels(sceneModel.getMainModel().getLogsModel(), sceneModel.getMainModel().getParametersModel()), (_, _) -> { });
        register(NavigationType.REPORTS, "ui/report/reports-view.fxml", ReportsController::setSceneModel, (controller, state) -> {
            if (state instanceof ReportNavigationState report) {
                controller.selectReport(report.getReportNode());
            }
        });
        register(NavigationType.PARAMETERS, "ui/parameters/parameters-view.fxml", (ParametersController controller, SceneModel sceneModel) ->
                controller.setMainModel(sceneModel.getMainModel()), (_, _) -> { });
        registerView(NavigationType.MAP, "ui/map/map-view.fxml");
        registerView(NavigationType.CONTINGENCIES, "ui/contingency/contingencies-view.fxml");
        registerView(NavigationType.LIMIT_SCALINGS, "ui/limitscaling/limit-scalings-view.fxml");
        registerView(NavigationType.SENSITIVITY_FACTORS, "ui/sensitivity/sensitivity-factors-view.fxml");
        registerView(NavigationType.CRAC, "ui/rao/crac-view.fxml");
        registerView(NavigationType.NETWORK_TABLE_VOLTAGE_ANGLE_LIMITS, "ui/network/tables/voltage-angle-limits-view.fxml");
        registerView(NavigationType.NETWORK_TABLE_COMPONENTS, "ui/network/tables/components-view.fxml");
        registerView(NavigationType.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS, "ui/network/tables/security-analysis-results-view.fxml");
        registerView(NavigationType.NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS, "ui/network/tables/sensitivity-analysis-results-view.fxml");
        registerView(NavigationType.NETWORK_TABLE_RAO_RESULTS, "ui/network/tables/rao-results-view.fxml");
        registerView(NavigationType.NETWORK_TABLE_VIOLATIONS, "ui/network/tables/violations-view.fxml");
        registerTable(NavigationType.NETWORK_TABLE_SUBSTATIONS, "ui/network/tables/substations-view.fxml",
                SubstationNavigationState.class, SubstationNavigationState::getSubstation, SubstationsTableController::goToSubstation);
        registerTable(NavigationType.NETWORK_TABLE_VOLTAGE_LEVELS, "ui/network/tables/voltage-levels-view.fxml",
                VoltageLevelNavigationState.class, VoltageLevelNavigationState::getVoltageLevel, VoltageLevelsController::goToVoltageLevel);
        registerTable(NavigationType.NETWORK_TABLE_BUSBAR_SECTIONS, "ui/network/tables/busbar-sections-view.fxml",
                BusbarSectionNavigationState.class, BusbarSectionNavigationState::getBusbarSection, BusbarSectionsController::goToBusbarSection);
        registerTable(NavigationType.NETWORK_TABLE_BUSES_BUS_VIEW, "ui/network/tables/buses-bus-view.fxml",
                BusNavigationState.class, BusNavigationState::getBus, BusesBusViewController::goToBus);
        registerTable(NavigationType.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW, "ui/network/tables/buses-bus-breaker-view.fxml",
                BusNavigationState.class, BusNavigationState::getBus, BusesBusBreakerViewController::goToBus);
        registerTable(NavigationType.NETWORK_TABLE_GENERATORS, "ui/network/tables/generators-view.fxml",
                GeneratorNavigationState.class, GeneratorNavigationState::getGenerator, GeneratorsController::goToGenerator);
        registerTable(NavigationType.NETWORK_TABLE_BATTERIES, "ui/network/tables/batteries-view.fxml",
                BatteryNavigationState.class, BatteryNavigationState::getBattery, BatteriesController::goToBattery);
        registerTable(NavigationType.NETWORK_TABLE_SHUNT_COMPENSATORS, "ui/network/tables/shunt-compensators-view.fxml",
                ShuntCompensatorNavigationState.class, ShuntCompensatorNavigationState::getShuntCompensator, ShuntCompensatorsController::goToShuntCompensator);
        registerTable(NavigationType.NETWORK_TABLE_STATIC_VAR_COMPENSATORS, "ui/network/tables/static-var-compensators-view.fxml",
                StaticVarCompensatorNavigationState.class, StaticVarCompensatorNavigationState::getStaticVarCompensator, StaticVarCompensatorsController::goToStaticVarCompensator);
        registerTable(NavigationType.NETWORK_TABLE_VSC_CONVERTER_STATIONS, "ui/network/tables/vsc-converter-stations-view.fxml",
                VscConverterStationNavigationState.class, VscConverterStationNavigationState::getVscConverterStation, VscConverterStationsController::goToVscConverterStation);
        registerTable(NavigationType.NETWORK_TABLE_LCC_CONVERTER_STATIONS, "ui/network/tables/lcc-converter-stations-view.fxml",
                LccConverterStationNavigationState.class, LccConverterStationNavigationState::getLccConverterStation, LccConverterStationsController::goToLccConverterStation);
        registerTable(NavigationType.NETWORK_TABLE_LOADS, "ui/network/tables/loads-view.fxml",
                LoadNavigationState.class, LoadNavigationState::getLoad, LoadsController::goToLoad);
        registerTable(NavigationType.NETWORK_TABLE_LINES, "ui/network/tables/lines-view.fxml",
                LineNavigationState.class, LineNavigationState::getLine, LinesController::goToLine);
        registerTable(NavigationType.NETWORK_TABLE_TRANSFORMERS, "ui/network/tables/transformers-view.fxml",
                TransformerNavigationState.class, TransformerNavigationState::getTransformer, TransformersController::goToTransformer);
        registerTable(NavigationType.NETWORK_TABLE_TIE_LINES, "ui/network/tables/tie-lines-view.fxml",
                TieLineNavigationState.class, TieLineNavigationState::getTieLine, TieLinesController::goToTieLine);
        registerTable(NavigationType.NETWORK_TABLE_BOUNDARY_LINES, "ui/network/tables/boundary-lines-view.fxml",
                BoundaryLineNavigationState.class, BoundaryLineNavigationState::getBoundaryLine, BoundaryLinesController::goToBoundaryLine);
        registerTable(NavigationType.NETWORK_TABLE_HVDC_LINES, "ui/network/tables/hvdc-lines-view.fxml",
                HvdcLineNavigationState.class, HvdcLineNavigationState::getHvdcLine, HvdcLinesController::goToHvdcLine);
        registerTable(NavigationType.NETWORK_TABLE_GROUNDS, "ui/network/tables/grounds-view.fxml",
                GroundNavigationState.class, GroundNavigationState::getGround, GroundsController::goToGround);
        registerTable(NavigationType.NETWORK_TABLE_AREAS, "ui/network/tables/areas-view.fxml",
                AreaNavigationState.class, AreaNavigationState::getArea, AreasController::goToArea);
        registerTable(NavigationType.NETWORK_TABLE_OVERLOAD_MANAGEMENT_SYSTEMS, "ui/network/tables/overload-management-systems-view.fxml",
                OverloadManagementSystemNavigationState.class, OverloadManagementSystemNavigationState::getOverloadManagementSystem, OverloadManagementSystemsController::goToOverloadManagementSystem);
    }

    private record Page<T extends DisposableController>(NavigationType type, String fxml, BiConsumer<T, SceneModel> setUp,
                                                        BiConsumer<T, NavigationState> show) {
        private LoadedPage load(SceneModel sceneModel) {
            FXMLLoader loader = new FXMLLoader(Pages.class.getResource(fxml), Messages.bundle());
            try {
                Parent root = loader.load();
                T controller = loader.getController();
                setUp.accept(controller, sceneModel);
                return new LoadedPage(type, root, controller, state -> show.accept(controller, state));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /**
     * A page's view, set up for a scene.
     */
    record LoadedPage(NavigationType type, Parent root, DisposableController controller, Consumer<NavigationState> showState) {
        void show(NavigationState state) {
            showState.accept(state);
        }
    }

    private Pages() {
    }

    static LoadedPage load(NavigationType type, SceneModel sceneModel) {
        return PAGES.get(type).load(sceneModel);
    }

    private static <T extends DisposableController> void register(NavigationType type, String fxml, BiConsumer<T, SceneModel> setUp,
                                                                  BiConsumer<T, NavigationState> show) {
        PAGES.put(type, new Page<>(type, fxml, setUp, show));
    }

    // a view without state of its own
    private static void registerView(NavigationType type, String fxml) {
        register(type, fxml, SceneView::setSceneModel, (_, _) -> { });
    }

    // a table, selecting the row of the state's object, if any
    private static <T extends SceneView, S extends NavigationState, I> void registerTable(NavigationType type, String fxml, Class<S> stateClass,
                                                                                          Function<S, I> object, BiConsumer<T, I> goTo) {
        register(type, fxml, (T controller, SceneModel sceneModel) -> controller.setSceneModel(sceneModel),
                (controller, state) -> goTo.accept(controller, stateClass.isInstance(state) ? object.apply(stateClass.cast(state)) : null));
    }
}
