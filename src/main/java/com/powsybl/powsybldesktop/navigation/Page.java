/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.navigation;

import java.util.Arrays;
import java.util.Optional;

/**
 * The pages a tab can show, each with its name in {@link Route routes}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public enum Page {
    NETWORKS("networks", "main.toolbar.networks", false),
    SUBSTATIONS("substations", "desktop.common.equipment.substation.plural", true),
    MAP("map", "main.toolbar.map", true),
    CONTINGENCIES("contingencies", "main.toolbar.contingencies", true),
    LIMIT_SCALINGS("limit-scalings", "main.toolbar.limitScalings", true),
    SENSITIVITY_FACTORS("sensitivity-factors", "main.toolbar.sensitivityFactors", true),
    CRAC("crac", "main.toolbar.crac", true),
    LOGS("logs", "main.toolbar.logs", false),
    NETWORK_TABLE_SUBSTATIONS("substations-table", "desktop.common.equipment.substation.plural", true),
    NETWORK_TABLE_VOLTAGE_LEVELS("voltage-levels", "desktop.common.equipment.voltageLevel.plural", true),
    NETWORK_TABLE_BUSBAR_SECTIONS("busbar-sections", "desktop.common.equipment.busbarSection.plural", true),
    NETWORK_TABLE_BUSES_BUS_VIEW("buses-bus-view", "desktop.common.equipment.busesBusBranchView", true),
    NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW("buses-bus-breaker-view", "desktop.common.equipment.busesBusBreakerView", true),
    NETWORK_TABLE_GENERATORS("generators", "desktop.common.equipment.generator.plural", true),
    NETWORK_TABLE_BATTERIES("batteries", "desktop.common.equipment.battery.plural", true),
    NETWORK_TABLE_SHUNT_COMPENSATORS("shunt-compensators", "desktop.common.equipment.shuntCompensator.plural", true),
    NETWORK_TABLE_STATIC_VAR_COMPENSATORS("static-var-compensators", "desktop.common.equipment.staticVarCompensator.plural", true),
    NETWORK_TABLE_VSC_CONVERTER_STATIONS("vsc-converter-stations", "desktop.common.equipment.vscConverterStation.plural", true),
    NETWORK_TABLE_LCC_CONVERTER_STATIONS("lcc-converter-stations", "desktop.common.equipment.lccConverterStation.plural", true),
    NETWORK_TABLE_LOADS("loads", "desktop.common.equipment.load.plural", true),
    NETWORK_TABLE_LINES("lines", "desktop.common.equipment.line.plural", true),
    NETWORK_TABLE_TRANSFORMERS("transformers", "desktop.common.equipment.transformer.plural", true),
    NETWORK_TABLE_TIE_LINES("tie-lines", "desktop.common.equipment.tieLine.plural", true),
    NETWORK_TABLE_BOUNDARY_LINES("boundary-lines", "desktop.common.equipment.boundaryLine.plural", true),
    NETWORK_TABLE_HVDC_LINES("hvdc-lines", "desktop.common.equipment.hvdcLine.plural", true),
    NETWORK_TABLE_GROUNDS("grounds", "desktop.common.equipment.ground.plural", true),
    NETWORK_TABLE_AREAS("areas", "desktop.common.equipment.area.plural", true),
    NETWORK_TABLE_OVERLOAD_MANAGEMENT_SYSTEMS("overload-management-systems", "desktop.common.equipment.overloadManagementSystem.plural", true),
    NETWORK_TABLE_VOLTAGE_ANGLE_LIMITS("voltage-angle-limits", "desktop.common.equipment.voltageAngleLimit.plural", true),
    NETWORK_TABLE_COMPONENTS("components", "main.toolbar.loadflowresult", true),
    NETWORK_TABLE_SECURITY_ANALYSIS_RESULTS("security-analysis-results", "main.toolbar.securityAnalysisResults", true),
    NETWORK_TABLE_SENSITIVITY_ANALYSIS_RESULTS("sensitivity-analysis-results", "main.toolbar.sensitivityAnalysisResults", true),
    NETWORK_TABLE_RAO_RESULTS("rao-results", "main.toolbar.raoResults", true),
    NETWORK_TABLE_VIOLATIONS("violations", "main.toolbar.violations", true),
    FLOW_VIOLATIONS("flow-violations", "violations.page", true),
    DISCONNECTED_ELEMENTS("disconnected-elements", "securityAnalysisResults.column.disconnectedElements", true),
    GEOGRAPHICAL_TAGS("geographical-tags", "substations.column.geographicalTags", true),
    REPORTS("reports", "main.toolbar.reports", false),
    PARAMETERS("parameters", "desktop.common.parameters", false),
    EQUIPMENT("equipment", "detail.open.tooltip", true),
    MEMORY("memory", "main.menu.help.memory", false),
    ABOUT("about", "main.about", false);

    private final String slug;
    private final String labelKey;
    private final boolean networkBound;

    Page(String slug, String labelKey, boolean networkBound) {
        this.slug = slug;
        this.labelKey = labelKey;
        this.networkBound = networkBound;
    }

    public String slug() {
        return slug;
    }

    public String labelKey() {
        return labelKey;
    }

    /**
     * Whether it always shows a network, or one of its objects.
     */
    public boolean isNetworkBound() {
        return networkBound;
    }

    public static Optional<Page> ofSlug(String slug) {
        return Arrays.stream(values()).filter(page -> page.slug.equals(slug)).findFirst();
    }
}
