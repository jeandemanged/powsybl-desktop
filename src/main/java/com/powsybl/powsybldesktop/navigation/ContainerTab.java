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
    SINGLE_LINE, AREA, SWITCHES,
    GENERATORS, BATTERIES, SHUNT_COMPENSATORS, STATIC_VAR_COMPENSATORS, VSC_CONVERTER_STATIONS, LCC_CONVERTER_STATIONS, LOADS,
    LINES, TRANSFORMERS, TIE_LINES, BOUNDARY_LINES, HVDC_LINES, GROUNDS,
    BUSBAR_SECTIONS, BUSES_BUS_VIEW, BUSES_BUS_BREAKER_VIEW
}
