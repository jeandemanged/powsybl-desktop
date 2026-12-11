/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.contingency;

import com.google.re2j.PatternSyntaxException;
import com.powsybl.commons.PowsyblException;
import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.ContingencyElement;
import com.powsybl.contingency.ContingencyElementFactory;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.contingency.list.ListOfContingencyLists;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.utils.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The network objects a contingency can trip, picked from the network (explicit contingency lists, the CRAC's
 * contingencies).
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class ContingencyElements {

    private static final Logger LOGGER = LoggerFactory.getLogger(ContingencyElements.class);

    private ContingencyElements() {
    }

    /**
     * The network's objects that can be contingency elements: branches (unpaired boundary lines included), injections,
     * HVDC lines, busbar sections and switches.
     */
    public static Stream<Identifiable<?>> candidates(Network network) {
        return Stream.<Stream<? extends Identifiable<?>>>of(network.getLineStream(), network.getTieLineStream(), network.getTwoWindingsTransformerStream(),
                network.getThreeWindingsTransformerStream(), network.getBoundaryLineStream().filter(line -> !line.isPaired()), network.getGeneratorStream(),
                network.getLoadStream(), network.getBatteryStream(), network.getShuntCompensatorStream(), network.getStaticVarCompensatorStream(),
                network.getHvdcLineStream(), network.getBusbarSectionStream(), network.getSwitchStream()).flatMap(stream -> stream.map(identifiable -> identifiable));
    }

    /**
     * The contingency element tripping {@code identifiable}.
     *
     * @throws IllegalArgumentException when it can't be one, with a message for the user
     */
    public static ContingencyElement element(Identifiable<?> identifiable) {
        try {
            return ContingencyElementFactory.create(identifiable);
        } catch (PowsyblException e) {
            throw new IllegalArgumentException(Messages.get("contingencies.notAnElement", identifiable.getId()), e);
        }
    }

    /**
     * Whether every element of {@code contingency} is in {@code network}, with its type. powsybl-core 7.4 to 7.5.1's
     * {@code Contingency.isValid} (and so {@code ContingencyList.getValidContingencies}) only tells about the last one:
     * each element's check overwrites the previous one's result.
     */
    public static boolean isValid(Contingency contingency, Network network) {
        return contingency.getElements().stream()
                .allMatch(element -> new Contingency(contingency.getId(), List.of(element)).isValid(network));
    }

    /**
     * The contingencies of {@code list} on {@code network}, those of an explicit list without the ones with an element
     * missing from it ({@link #isValid}): what an analysis is given. To be called instead of
     * {@code ContingencyList.getContingencies(network)}, which keeps an explicit list's contingency when only its last
     * element is in the network (see {@link #isValid}). The lists generated from the network (criteria, identifiers)
     * only resolve to elements found in it.
     */
    public static List<Contingency> contingencies(ContingencyList list, Network network) {
        return contingencies(list, network, true);
    }

    /**
     * The contingencies of {@code list} on {@code network}, those of an explicit list all kept, valid or not ({@link
     * #isValid}): for what tells the invalid ones apart (the contingencies view, the CRAC's additions).
     */
    public static List<Contingency> contingenciesWithInvalid(ContingencyList list, Network network) {
        return contingencies(list, network, false);
    }

    /**
     * The ids of the contingencies an analysis is given for {@code lists} (the enabled ones), deduplicated as it does
     * ({@link ContingencyNames#deduplicate}): those offered for a specific contingency context. A list that can't be
     * evaluated is skipped (an imported list the contingencies view tells about). Slow on a large network: off the FX
     * thread.
     */
    public static List<String> analysisIds(List<ContingencyList> lists, Network network) {
        List<Contingency> contingencies = new ArrayList<>();
        for (ContingencyList list : lists) {
            try {
                contingencies.addAll(contingencies(list, network));
            } catch (PowsyblException | IllegalArgumentException | PatternSyntaxException e) {
                LOGGER.warn("Contingency list '{}' could not be evaluated: {}", list.getName(), e.toString());
            }
        }
        return ContingencyNames.deduplicate(contingencies).stream().map(Contingency::getId).toList();
    }

    private static List<Contingency> contingencies(ContingencyList list, Network network, boolean validOnly) {
        return switch (list) {
            case DefaultContingencyList explicit -> explicit.getContingencies().stream()
                    .filter(contingency -> !validOnly || isValid(contingency, network))
                    .toList();
            case ListOfContingencyLists lists -> lists.getContingencyLists().stream()
                    .flatMap(child -> contingencies(child, network, validOnly).stream())
                    .toList();
            default -> list.getContingencies(network);
        };
    }
}
