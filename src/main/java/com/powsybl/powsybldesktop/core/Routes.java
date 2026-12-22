/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.core;

import com.powsybl.commons.report.ReportNode;
import com.powsybl.iidm.network.Container;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.navigation.ContainerTab;
import com.powsybl.powsybldesktop.navigation.Page;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.utils.Labels;
import com.powsybl.powsybldesktop.utils.Messages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Builds the {@link Route routes} of the loaded networks' pages, and resolves them back; views never write one by hand.
 * A route is {@code /page}, or {@code /network/<key>/page[/<object id>]}. The key is given to each root network when it
 * is loaded, as two loaded networks can have the same id, and stays the same if the network is renamed; a subnetwork's
 * is its root network's followed by its own id.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class Routes {

    private static final String NETWORK = "network";
    private static final String SELECTED = "selected";
    private static final String TAB = "tab";
    private static final String REPORT = "report";
    private static final String STATES = "states";
    private static final String ALL_STATES = "all";
    private static final String ONE_STATE = "one";
    private static final String CONTINGENCY = "contingency";
    private static final char SUBNETWORK_SEPARATOR = ':';
    // enough to recognize an object, several tabs being shown side by side
    private static final int TAB_NAME_LENGTH = 20;
    private static final int TAB_NETWORK_LENGTH = 15;
    private static final int HISTORY_NAME_LENGTH = 40;
    private static final int KEY_INDEX = 1;
    private static final int PAGE_INDEX = 2;
    private static final int OBJECT_INDEX = 3;

    // by root network
    private final Map<Network, String> keys = new HashMap<>();
    // never reused: a cleared report's route must not show another one
    private final Map<ReportNode, Integer> reportNumbers = new IdentityHashMap<>();
    private int lastReportNumber;

    Routes() {
    }

    void register(Network rootNetwork) {
        // the separator is the subnetworks'
        String base = rootNetwork.getId().replace(SUBNETWORK_SEPARATOR, '-');
        String key = base;
        for (int i = 2; keys.containsValue(key); i++) {
            key = base + "~" + i;
        }
        keys.put(rootNetwork, key);
    }

    void unregister(Network rootNetwork) {
        keys.remove(rootNetwork);
    }

    void register(ReportNode report) {
        lastReportNumber++;
        reportNumbers.put(report, lastReportNumber);
    }

    void unregisterReports() {
        reportNumbers.clear();
    }

    /**
     * A page showing no network.
     */
    public Route page(Page page) {
        return page(page, null);
    }

    /**
     * A page of {@code network}, asking for that very network, which is ignored by the pages showing none.
     */
    public Route page(Page page, Network network) {
        boolean withNetwork = network != null && (page.isNetworkBound() || page == Page.NETWORKS);
        return withNetwork ? Route.of(NETWORK, key(network), page.slug()) : Route.of(page.slug());
    }

    /**
     * A page showing all the objects of a kind, with the row of {@code selected} selected.
     */
    public Route table(Page page, Identifiable<?> selected) {
        return page(page, selected.getParentNetwork()).with(SELECTED, selected.getId());
    }

    /**
     * The substations page on {@code container}, showing its {@code tab}, with the row of {@code selected} selected if
     * not null.
     */
    public Route container(Container<?> container, ContainerTab tab, Identifiable<?> selected) {
        return object(Page.SUBSTATIONS, container).with(TAB, slug(tab)).with(SELECTED, selected == null ? null : selected.getId());
    }

    public Route container(Container<?> container, ContainerTab tab) {
        return container(container, tab, null);
    }

    /**
     * The substations page on the single line diagram of {@code container}.
     */
    public Route container(Container<?> container) {
        return container(container, ContainerTab.SINGLE_LINE);
    }

    /**
     * The flow violations of {@code equipment} in the present state of its network.
     */
    public Route flowViolations(Identifiable<?> equipment) {
        return object(Page.FLOW_VIOLATIONS, equipment);
    }

    /**
     * The flow violations of {@code equipment} in all the states of the security analysis results.
     */
    public Route securityAnalysisFlowViolations(Identifiable<?> equipment) {
        return flowViolations(equipment).with(STATES, ALL_STATES);
    }

    /**
     * The flow violations of {@code equipment} after {@code contingencyId}, along those before it, or only the latter if
     * null, in the security analysis results.
     */
    public Route securityAnalysisFlowViolations(Identifiable<?> equipment, String contingencyId) {
        return flowViolations(equipment).with(STATES, ONE_STATE).with(CONTINGENCY, contingencyId);
    }

    /**
     * Whether the flow violations are those of the security analysis results.
     */
    public boolean isSecurityAnalysis(Route route) {
        return route.param(STATES) != null;
    }

    public boolean isAllStates(Route route) {
        return ALL_STATES.equals(route.param(STATES));
    }

    /**
     * The elements {@code contingencyId} disconnected in the security analysis results of {@code network}.
     */
    public Route disconnectedElements(Network network, String contingencyId) {
        return page(Page.DISCONNECTED_ELEMENTS, network).with(CONTINGENCY, contingencyId);
    }

    /**
     * The id of the contingency, null if none.
     */
    public String contingencyOf(Route route) {
        return route.param(CONTINGENCY);
    }

    /**
     * The reports page on {@code report}, or without selecting it if it was cleared since.
     */
    public Route report(ReportNode report) {
        Integer number = reportNumbers.get(report);
        return page(Page.REPORTS).with(REPORT, number == null ? null : String.valueOf(number));
    }

    /**
     * The parameters page on its tab at {@code tabIndex}.
     */
    public Route parameters(int tabIndex) {
        return innerTab(page(Page.PARAMETERS), tabIndex);
    }

    /**
     * {@code route} on the page's tab at {@code index}. The substations page's are {@link ContainerTab}s instead.
     */
    public Route innerTab(Route route, int index) {
        return route.with(TAB, String.valueOf(index));
    }

    /**
     * {@code route}, a table's, with the row of {@code object} selected.
     */
    public Route selecting(Route route, Identifiable<?> object) {
        return route.with(SELECTED, object.getId());
    }

    /**
     * The page's tab, the first one unless told otherwise.
     */
    public int innerTabOf(Route route) {
        return route.param(TAB) == null ? 0 : Integer.parseInt(route.param(TAB));
    }

    /**
     * What to show instead of {@code route} once the user picked {@code network}: the same page, unless it is about an
     * object or a result of the former network.
     */
    public Route switchNetwork(Route route, Network network) {
        Page page = pageOf(route);
        if (page.isNetworkBound() && (hasObject(route) || contingencyOf(route) != null) && page != Page.SUBSTATIONS) {
            return page(Page.NETWORKS, network);
        }
        return page.isNetworkBound() || page == Page.NETWORKS ? page(page, network) : route;
    }

    /**
     * A page about a single object.
     */
    public Route object(Page page, Identifiable<?> object) {
        return Route.of(NETWORK, key(object.getParentNetwork()), page.slug(), object.getId());
    }

    private String key(Network network) {
        Network root = network.getNetwork();
        String rootKey = Objects.requireNonNull(keys.get(root), () -> "Network " + root.getId() + " is not loaded");
        return network == root ? rootKey : rootKey + SUBNETWORK_SEPARATOR + network.getId();
    }

    private static boolean hasNetwork(Route route) {
        return route.path().size() > PAGE_INDEX && NETWORK.equals(route.path().getFirst());
    }

    private static boolean hasObject(Route route) {
        return hasNetwork(route) && route.path().size() > OBJECT_INDEX;
    }

    public Page pageOf(Route route) {
        String slug = hasNetwork(route) ? route.path().get(PAGE_INDEX) : route.path().getFirst();
        return Page.ofSlug(slug).orElseThrow(() -> new IllegalArgumentException("No such page: " + route));
    }

    /**
     * The network of the route, null if it has none or if it is no longer loaded.
     */
    public Network networkOf(Route route) {
        if (!hasNetwork(route)) {
            return null;
        }
        String key = route.path().get(KEY_INDEX);
        int separator = key.indexOf(SUBNETWORK_SEPARATOR);
        String rootKey = rootKey(route);
        Network root = keys.entrySet().stream()
                .filter(entry -> entry.getValue().equals(rootKey))
                .map(Map.Entry::getKey)
                .findFirst().orElse(null);
        return root == null || separator < 0 ? root : root.getSubnetwork(key.substring(separator + 1));
    }

    /**
     * What the page is about, null if about no object, or one no longer in the network.
     */
    public Identifiable<?> objectOf(Route route) {
        return hasObject(route) ? find(route, route.path().get(OBJECT_INDEX)) : null;
    }

    /**
     * The object whose row is selected, null if none, or one no longer in the network.
     */
    public Identifiable<?> selectedOf(Route route) {
        String id = route.param(SELECTED);
        return id == null ? null : find(route, id);
    }

    /**
     * The inner tab of the substations page, the single line diagram unless told otherwise.
     */
    public ContainerTab tabOf(Route route) {
        return Arrays.stream(ContainerTab.values()).filter(tab -> slug(tab).equals(route.param(TAB))).findFirst().orElse(ContainerTab.SINGLE_LINE);
    }

    private static String slug(ContainerTab tab) {
        return tab.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * The report selected, null if none, or if it was cleared since.
     */
    public ReportNode reportOf(Route route) {
        return reportNumbers.entrySet().stream()
                .filter(entry -> String.valueOf(entry.getValue()).equals(route.param(REPORT)))
                .map(Map.Entry::getKey)
                .findFirst().orElse(null);
    }

    // looked up in the root network, where ids are unique; the bus view's buses are computed, not network objects, and so
    // are the bus/breaker view's in a node/breaker voltage level, some having the id of a bus view's one
    private Identifiable<?> find(Route route, String id) {
        Network network = networkOf(route);
        if (network == null) {
            return null;
        }
        if (pageOf(route) == Page.NETWORK_TABLE_BUSES_BUS_BREAKER_VIEW) {
            return network.getNetwork().getBusBreakerView().getBus(id);
        }
        Identifiable<?> identifiable = network.getNetwork().getIdentifiable(id);
        return identifiable != null ? identifiable : network.getNetwork().getBusView().getBus(id);
    }

    /**
     * Whether the route asks for its network itself, rather than for an object that its root network would show too.
     */
    public boolean asksForNetwork(Route route) {
        return hasNetwork(route) && !hasObject(route) && route.param(SELECTED) == null;
    }

    /**
     * The same route in {@code network}, e.g. the root network of the one it was built for.
     */
    public Route in(Route route, Network network) {
        return withSegment(route, KEY_INDEX, key(network));
    }

    /**
     * What is left of the route once objects or networks were removed: itself, the same page without the missing
     * object, or null if there is nothing left to show.
     */
    public Route surviving(Route route) {
        if (!hasNetwork(route)) {
            return route;
        }
        if (networkOf(route) == null) {
            return null;
        }
        if (hasObject(route) && objectOf(route) == null) {
            return pageOf(route) == Page.SUBSTATIONS ? new Route(route.path().subList(0, OBJECT_INDEX), Map.of()) : null;
        }
        return selectedOf(route) == null ? route.with(SELECTED, null) : route;
    }

    /**
     * The route after an object or subnetwork got another id.
     */
    public Route renamed(Route route, ObjectRenaming renaming) {
        String rootKey = keys.get(renaming.rootNetwork());
        if (!hasNetwork(route) || !rootKey(route).equals(rootKey)) {
            return route;
        }
        String oldId = renaming.oldId();
        String newId = renaming.newId();
        Route renamed = route.path().get(KEY_INDEX).equals(rootKey + SUBNETWORK_SEPARATOR + oldId)
                ? withSegment(route, KEY_INDEX, rootKey + SUBNETWORK_SEPARATOR + newId) : route;
        if (hasObject(renamed) && oldId.equals(renamed.path().get(OBJECT_INDEX))) {
            renamed = withSegment(renamed, OBJECT_INDEX, newId);
        }
        return oldId.equals(renamed.param(SELECTED)) ? renamed.with(SELECTED, newId) : renamed;
    }

    // no root network's key has the separator
    private static String rootKey(Route route) {
        String key = route.path().get(KEY_INDEX);
        int separator = key.indexOf(SUBNETWORK_SEPARATOR);
        return separator < 0 ? key : key.substring(0, separator);
    }

    private static Route withSegment(Route route, int index, String segment) {
        List<String> path = new ArrayList<>(route.path());
        path.set(index, segment);
        return new Route(path, route.params());
    }

    /**
     * The title of a tab: the object shown, if any, shortened, then the page. Its network, only told if
     * {@code withNetwork}, is in the toolbar.
     */
    public String title(Route route, boolean withNetwork) {
        Network network = withNetwork ? networkOf(route) : null;
        return join(subject(route, TAB_NAME_LENGTH), pageLabel(route), network == null ? null : Labels.elideMiddle(network.getNameOrId(), TAB_NETWORK_LENGTH));
    }

    /**
     * An entry of the history of a tab showing {@code shown}: its title, and what tells it from the other entries of the
     * same page, the row selected or the contingency. Its network is told if another one.
     */
    public String historyLabel(Route route, Network shown) {
        Network network = networkOf(route);
        return join(subject(route, HISTORY_NAME_LENGTH), pageLabel(route) + detail(route, HISTORY_NAME_LENGTH),
                network == null || network == shown ? null : Labels.elideMiddle(network.getNameOrId(), HISTORY_NAME_LENGTH));
    }

    /**
     * All of the above, in full.
     */
    public String describe(Route route) {
        Network network = networkOf(route);
        return join(subject(route, Integer.MAX_VALUE), pageLabel(route) + detail(route, Integer.MAX_VALUE), network == null ? null : network.getNameOrId());
    }

    private static String join(String... parts) {
        return Arrays.stream(parts).filter(Objects::nonNull).collect(Collectors.joining(" – "));
    }

    private String pageLabel(Route route) {
        Page page = pageOf(route);
        // the substations page's tabs are about the container
        return Messages.get(page == Page.SUBSTATIONS && objectOf(route) != null ? tabOf(route).labelKey() : page.labelKey());
    }

    // what the page is about, null if nothing in particular
    private String subject(Route route, int maxLength) {
        Identifiable<?> object = objectOf(route);
        ReportNode report = reportOf(route);
        String subject = object != null ? object.getNameOrId()
                : report != null ? report.getMessage()
                : pageOf(route) == Page.DISCONNECTED_ELEMENTS ? contingencyOf(route) : null;
        return subject == null ? null : Labels.elideMiddle(subject, maxLength);
    }

    private String detail(Route route, int maxLength) {
        Identifiable<?> selected = selectedOf(route);
        String detail = selected != null ? selected.getNameOrId() : pageOf(route) == Page.FLOW_VIOLATIONS ? contingencyOf(route) : null;
        return detail == null ? "" : " (" + Labels.elideMiddle(detail, maxLength) + ")";
    }
}
