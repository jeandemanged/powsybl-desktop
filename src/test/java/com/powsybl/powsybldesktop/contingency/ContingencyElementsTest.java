/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.contingency;

import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.ContingencyElementType;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.contingency.list.ListOfContingencyLists;
import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.utils.Messages;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class ContingencyElementsTest {

    private final Network network = IeeeCdfNetworkFactory.create14();

    @Test
    void contingencyIsValidOnlyWhenEveryElementIsInTheNetwork() {
        assertTrue(ContingencyElements.isValid(Contingency.builder("both").addLine("L1-2-1").addGenerator("B1-G").build(), network));
        // PowSyBl's own check only reads the last element
        Contingency missingFirst = Contingency.builder("missing-first").addLine("missing").addLine("L1-2-1").build();
        assertFalse(ContingencyElements.isValid(missingFirst, network));
        assertFalse(ContingencyElements.isValid(Contingency.generator("L1-2-1"), network));
    }

    @Test
    void analysesAreGivenTheValidContingenciesOnly() {
        Contingency valid = Contingency.line("L1-2-1");
        Contingency missingFirst = Contingency.builder("missing-first").addLine("missing").addLine("L1-2-1").build();
        DefaultContingencyList explicit = new DefaultContingencyList("explicit", List.of(valid, missingFirst));
        // PowSyBl keeps the contingency whose last element only is in the network
        assertEquals(List.of(valid, missingFirst), explicit.getContingencies(network));
        assertEquals(List.of(valid), ContingencyElements.contingencies(explicit, network));
        ListOfContingencyLists lists = new ListOfContingencyLists("all", List.of(explicit));
        assertEquals(List.of(valid), ContingencyElements.contingencies(lists, network));
        assertEquals(List.of(valid, missingFirst), ContingencyElements.contingenciesWithInvalid(lists, network));
    }

    @Test
    void elementOfANetworkObject() {
        assertEquals(ContingencyElementType.LINE, ContingencyElements.element(network.getLine("L1-2-1")).getType());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ContingencyElements.element(network.getVoltageLevel("VL1")));
        assertEquals(Messages.get("contingencies.notAnElement", "VL1"), e.getMessage());
        assertTrue(ContingencyElements.candidates(network).anyMatch(identifiable -> identifiable.getId().equals("B1-G")));
    }
}
