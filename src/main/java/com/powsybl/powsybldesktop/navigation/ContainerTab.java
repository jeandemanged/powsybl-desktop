/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.navigation;

/**
 * The inner tabs of the substations page: the two diagrams, then one per kind of equipment the selected container has.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public enum ContainerTab {
    SINGLE_LINE("desktop.common.singleLineDiagram"),
    AREA("desktop.common.networkAreaDiagram"),
    SWITCHES("desktop.common.equipment.switch.plural"),
    GENERATORS("desktop.common.equipment.generator.plural"),
    BATTERIES("desktop.common.equipment.battery.plural"),
    SHUNT_COMPENSATORS("desktop.common.equipment.shuntCompensator.plural"),
    STATIC_VAR_COMPENSATORS("desktop.common.equipment.staticVarCompensator.plural"),
    VSC_CONVERTER_STATIONS("desktop.common.equipment.vscConverterStation.plural"),
    LCC_CONVERTER_STATIONS("desktop.common.equipment.lccConverterStation.plural"),
    LOADS("desktop.common.equipment.load.plural"),
    LINES("desktop.common.equipment.line.plural"),
    TRANSFORMERS("desktop.common.equipment.transformer.plural"),
    TIE_LINES("desktop.common.equipment.tieLine.plural"),
    BOUNDARY_LINES("desktop.common.equipment.boundaryLine.plural"),
    HVDC_LINES("desktop.common.equipment.hvdcLine.plural"),
    GROUNDS("desktop.common.equipment.ground.plural"),
    BUSBAR_SECTIONS("desktop.common.equipment.busbarSection.plural"),
    BUSES_BUS_VIEW("desktop.common.equipment.busesBusBranchView"),
    BUSES_BUS_BREAKER_VIEW("desktop.common.equipment.busesBusBreakerView");

    private final String labelKey;

    ContainerTab(String labelKey) {
        this.labelKey = labelKey;
    }

    public String labelKey() {
        return labelKey;
    }
}
