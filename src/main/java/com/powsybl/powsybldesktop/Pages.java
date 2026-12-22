/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.commons.report.ReportNode;
import com.powsybl.iidm.network.Area;
import com.powsybl.iidm.network.Battery;
import com.powsybl.iidm.network.BoundaryLine;
import com.powsybl.iidm.network.Bus;
import com.powsybl.iidm.network.BusbarSection;
import com.powsybl.iidm.network.Container;
import com.powsybl.iidm.network.Generator;
import com.powsybl.iidm.network.Ground;
import com.powsybl.iidm.network.HvdcLine;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.LccConverterStation;
import com.powsybl.iidm.network.Line;
import com.powsybl.iidm.network.Load;
import com.powsybl.iidm.network.OverloadManagementSystem;
import com.powsybl.iidm.network.ShuntCompensator;
import com.powsybl.iidm.network.StaticVarCompensator;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.TieLine;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.iidm.network.VscConverterStation;
import com.powsybl.powsybldesktop.core.Routes;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.ui.DisposableController;
import com.powsybl.powsybldesktop.ui.about.AboutController;
import com.powsybl.powsybldesktop.ui.logs.LogsViewController;
import com.powsybl.powsybldesktop.ui.memory.MemoryController;
import com.powsybl.powsybldesktop.ui.network.NetworksController;
import com.powsybl.powsybldesktop.ui.network.SubstationsController;
import com.powsybl.powsybldesktop.ui.network.detail.EquipmentDetails;
import com.powsybl.powsybldesktop.ui.network.tables.AreasController;
import com.powsybl.powsybldesktop.ui.network.tables.BatteriesController;
import com.powsybl.powsybldesktop.ui.network.tables.BoundaryLinesController;
import com.powsybl.powsybldesktop.ui.network.tables.BusbarSectionsController;
import com.powsybl.powsybldesktop.ui.network.tables.BusesBusBreakerViewController;
import com.powsybl.powsybldesktop.ui.network.tables.BusesBusViewController;
import com.powsybl.powsybldesktop.ui.network.tables.DisconnectedElementsController;
import com.powsybl.powsybldesktop.ui.network.tables.FlowViolationsController;
import com.powsybl.powsybldesktop.ui.network.tables.GeneratorsController;
import com.powsybl.powsybldesktop.ui.network.tables.GeographicalTagsController;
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
import com.powsybl.powsybldesktop.ui.window.InnerTabs;
import com.powsybl.powsybldesktop.ui.window.LoadedView;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SceneView;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The page of each {@link Page}: its FXML view, how its controller is set up and how it shows a route. The only place knowing every view.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class Pages {

    private static final Map<Page, View<?>> VIEWS = new EnumMap<>(Page.class);
    // the substations page's depend on its container, the networks page's are those of a panel
    private static final Set<Page> OWN_TABS = EnumSet.of(Page.SUBSTATIONS, Page.NETWORKS);

    static {
        register(Page.NETWORKS, "ui/network/networks-view.fxml", NetworksController::setSceneModel,
                (controller, routes, route) -> controller.navigateTo(routes.networkOf(route)));
        register(Page.SUBSTATIONS, "ui/network/substations-view.fxml", SubstationsController::setSceneModel, (controller, routes, route) -> {
            if (routes.objectOf(route) instanceof Container<?> container) {
                controller.navigateTo(container, routes.tabOf(route), routes.selectedOf(route));
            } else {
                controller.navigateTo(null);
            }
        });
        register(Page.LOGS, "ui/logs/logs-view.fxml", (LogsViewController controller, SceneModel sceneModel) ->
                controller.setModels(sceneModel.getMainModel().getLogsModel(), sceneModel.getMainModel().getParametersModel()), (_, _, _) -> { });
        register(Page.REPORTS, "ui/report/reports-view.fxml", ReportsController::setSceneModel, (controller, routes, route) -> {
            ReportNode report = routes.reportOf(route);
            if (report != null) {
                controller.selectReport(report);
            }
        });
        register(Page.PARAMETERS, "ui/parameters/parameters-view.fxml", ParametersController::setSceneModel, (_, _, _) -> { });
        register(Page.MEMORY, "ui/memory/memory-view.fxml", MemoryController::setSceneModel, (_, _, _) -> { });
        register(Page.ABOUT, "ui/about/about-view.fxml", (AboutController _, SceneModel _) -> { }, (_, _, _) -> { });
        register(Page.FLOW_VIOLATIONS, "ui/network/tables/flow-violations-view.fxml", FlowViolationsController::setSceneModel,
                (controller, routes, route) -> {
                    Identifiable<?> equipment = routes.objectOf(route);
                    if (!routes.isSecurityAnalysis(route)) {
                        controller.show(equipment);
                    } else if (routes.isAllStates(route)) {
                        controller.showAllStates(equipment);
                    } else {
                        controller.showState(equipment, routes.contingencyOf(route));
                    }
                });
        register(Page.DISCONNECTED_ELEMENTS, "ui/network/tables/disconnected-elements-view.fxml", DisconnectedElementsController::setSceneModel,
                (controller, routes, route) -> controller.show(routes.contingencyOf(route)));
        register(Page.GEOGRAPHICAL_TAGS, "ui/network/tables/geographical-tags-view.fxml", GeographicalTagsController::setSceneModel,
                (controller, routes, route) -> controller.show((Substation) routes.objectOf(route)));
        registerView(Page.MAP, "ui/map/map-view.fxml");
        registerView(Page.CONTINGENCIES, "ui/contingency/contingencies-view.fxml");
        registerView(Page.LIMIT_SCALINGS, "ui/limitscaling/limit-scalings-view.fxml");
        registerView(Page.SENSITIVITY_FACTORS, "ui/sensitivity/sensitivity-factors-view.fxml");
        registerView(Page.CRAC, "ui/rao/crac-view.fxml");
        registerView(Page.NETWORK_TABLE_VOLTAGE_ANGLE_LIMITS, "ui/network/tables/voltage-angle-limits-view.fxml");
        registerView(Page.NETWORK_TABLE_COMPONENTS, "ui/network/tables/components-view.fxml");
        registerView(Page.NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS, "ui/network/tables/security-analysis-results-view.fxml");
        registerView(Page.NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS, "ui/network/tables/sensitivity-analysis-results-view.fxml");
        registerView(Page.NETWORK_TABLE_RAO_RESULTS, "ui/network/tables/rao-results-view.fxml");
        registerView(Page.NETWORK_TABLE_VIOLATIONS, "ui/network/tables/violations-view.fxml");
        registerTable(Page.NETWORK_TABLE_SUBSTATIONS, "ui/network/tables/substations-view.fxml", Substation.class,
                SubstationsTableController::goToSubstation);
        registerTable(Page.NETWORK_TABLE_VOLTAGE_LEVELS, "ui/network/tables/voltage-levels-view.fxml", VoltageLevel.class,
                VoltageLevelsController::goToVoltageLevel);
        registerTable(Page.NETWORK_TABLE_BUSBAR_SECTIONS, "ui/network/tables/busbar-sections-view.fxml", BusbarSection.class,
                BusbarSectionsController::goToBusbarSection);
        registerTable(Page.NETWORK_TABLE_BUSES_BUS_VIEW, "ui/network/tables/buses-bus-view.fxml", Bus.class,
                BusesBusViewController::goToBus);
        registerTable(Page.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW, "ui/network/tables/buses-bus-breaker-view.fxml", Bus.class,
                BusesBusBreakerViewController::goToBus);
        registerTable(Page.NETWORK_TABLE_GENERATORS, "ui/network/tables/generators-view.fxml", Generator.class,
                GeneratorsController::goToGenerator);
        registerTable(Page.NETWORK_TABLE_BATTERIES, "ui/network/tables/batteries-view.fxml", Battery.class,
                BatteriesController::goToBattery);
        registerTable(Page.NETWORK_TABLE_SHUNT_COMPENSATORS, "ui/network/tables/shunt-compensators-view.fxml", ShuntCompensator.class,
                ShuntCompensatorsController::goToShuntCompensator);
        registerTable(Page.NETWORK_TABLE_STATIC_VAR_COMPENSATORS, "ui/network/tables/static-var-compensators-view.fxml", StaticVarCompensator.class,
                StaticVarCompensatorsController::goToStaticVarCompensator);
        registerTable(Page.NETWORK_TABLE_VSC_CONVERTER_STATIONS, "ui/network/tables/vsc-converter-stations-view.fxml", VscConverterStation.class,
                VscConverterStationsController::goToVscConverterStation);
        registerTable(Page.NETWORK_TABLE_LCC_CONVERTER_STATIONS, "ui/network/tables/lcc-converter-stations-view.fxml", LccConverterStation.class,
                LccConverterStationsController::goToLccConverterStation);
        registerTable(Page.NETWORK_TABLE_LOADS, "ui/network/tables/loads-view.fxml", Load.class,
                LoadsController::goToLoad);
        registerTable(Page.NETWORK_TABLE_LINES, "ui/network/tables/lines-view.fxml", Line.class,
                LinesController::goToLine);
        registerTable(Page.NETWORK_TABLE_TRANSFORMERS, "ui/network/tables/transformers-view.fxml", Identifiable.class,
                TransformersController::goToTransformer);
        registerTable(Page.NETWORK_TABLE_TIE_LINES, "ui/network/tables/tie-lines-view.fxml", TieLine.class,
                TieLinesController::goToTieLine);
        registerTable(Page.NETWORK_TABLE_BOUNDARY_LINES, "ui/network/tables/boundary-lines-view.fxml", BoundaryLine.class,
                BoundaryLinesController::goToBoundaryLine);
        registerTable(Page.NETWORK_TABLE_HVDC_LINES, "ui/network/tables/hvdc-lines-view.fxml", HvdcLine.class,
                HvdcLinesController::goToHvdcLine);
        registerTable(Page.NETWORK_TABLE_GROUNDS, "ui/network/tables/grounds-view.fxml", Ground.class,
                GroundsController::goToGround);
        registerTable(Page.NETWORK_TABLE_AREAS, "ui/network/tables/areas-view.fxml", Area.class,
                AreasController::goToArea);
        registerTable(Page.NETWORK_TABLE_OVERLOAD_MANAGEMENT_SYSTEMS, "ui/network/tables/overload-management-systems-view.fxml", OverloadManagementSystem.class,
                OverloadManagementSystemsController::goToOverloadManagementSystem);
    }

    /**
     * Shows a route in a page's view.
     */
    @FunctionalInterface
    private interface Show<T> {
        void show(T controller, Routes routes, Route route);
    }

    private record View<T extends DisposableController>(String fxml, BiConsumer<T, SceneModel> setUp, Show<T> show) {
        private LoadedPage load(Page page, SceneModel sceneModel) {
            FXMLLoader loader = new FXMLLoader(Pages.class.getResource(fxml), Messages.bundle());
            try {
                Parent root = loader.load();
                T controller = loader.getController();
                setUp.accept(controller, sceneModel);
                return new LoadedPage(page, null, new LoadedView(root, controller), route -> show.show(controller, sceneModel.routes(), route));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /**
     * A page's view, set up for a tab.
     *
     * @param object what the view is about if it can't show another one, else null
     */
    record LoadedPage(Page page, Identifiable<?> object, LoadedView view, Consumer<Route> show) {
        /**
         * Whether the view can show {@code route}, or another must be loaded.
         */
        boolean canShow(Routes routes, Route route) {
            return routes.pageOf(route) == page && (object == null || object == routes.objectOf(route));
        }
    }

    private Pages() {
    }

    /**
     * Loads the view of the page of {@code route}, not showing it yet.
     */
    static LoadedPage load(Route route, SceneModel sceneModel) {
        Page page = sceneModel.routes().pageOf(route);
        LoadedPage loaded;
        if (page == Page.EQUIPMENT) {
            Identifiable<?> equipment = sceneModel.routes().objectOf(route);
            loaded = new LoadedPage(page, equipment, EquipmentDetails.load(equipment, sceneModel), _ -> { });
        } else {
            loaded = VIEWS.get(page).load(page, sceneModel);
        }
        return OWN_TABS.contains(page) ? loaded : withInnerTabs(loaded, sceneModel);
    }

    private static LoadedPage withInnerTabs(LoadedPage loaded, SceneModel sceneModel) {
        return InnerTabs.of(loaded.view().root(), sceneModel)
                .map(tabs -> new LoadedPage(loaded.page(), loaded.object(), loaded.view(), route -> {
                    tabs.select(sceneModel.routes().innerTabOf(route));
                    loaded.show().accept(route);
                })).orElse(loaded);
    }

    private static <T extends DisposableController> void register(Page page, String fxml, BiConsumer<T, SceneModel> setUp, Show<T> show) {
        VIEWS.put(page, new View<>(fxml, setUp, show));
    }

    // a view without state of its own
    private static void registerView(Page page, String fxml) {
        register(page, fxml, SceneView::setSceneModel, (_, _, _) -> { });
    }

    // a table, selecting the row of the route's object, if any
    private static <T extends SceneView, I> void registerTable(Page page, String fxml, Class<I> type, BiConsumer<T, I> goTo) {
        register(page, fxml, (T controller, SceneModel sceneModel) -> controller.setSceneModel(sceneModel), (controller, routes, route) -> {
            Object selected = routes.selectedOf(route);
            goTo.accept(controller, type.isInstance(selected) ? type.cast(selected) : null);
        });
    }
}
