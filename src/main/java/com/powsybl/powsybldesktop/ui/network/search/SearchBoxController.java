/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.search;

import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.NetworkStudy;
import com.powsybl.powsybldesktop.core.UnexpectedErrors;
import com.powsybl.powsybldesktop.search.NetworkSearch;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.beans.value.ChangeListener;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Reusable search box: debounces text input, queries the {@link MainModel}'s shared, per-network
 * {@link NetworkSearchIndex} off the FX thread, and cycles through matches (ranked best first) with previous/next
 * buttons. Disabled with an "indexing" status while the bound network's index is still being built (see
 * {@link MainModel#searchIndexStateProperty()}), and re-runs whatever query is currently active whenever
 * {@link MainModel#updateProperty()} fires - the index's bus entries are refreshed in place by
 * {@code MainController} on every such change, which a query in progress would otherwise not notice since it
 * doesn't affect {@link MainModel#searchIndexStateProperty()}. Such a refresh keeps the current match and doesn't
 * reveal it again. When a query has no precise match, {@link NetworkSearchIndex}
 * falls back to fuzzy/typo-tolerant matching and flags the result {@link NetworkSearchIndex.Result#approximate()};
 * this is surfaced by appending an "(Approximate match)"-style hint to the status label. Included via
 * {@code fx:include} in the substations, generators, shunt compensators, static var compensators, loads, lines,
 * transformers, tie lines, boundary lines and map views, each supplying its own way of revealing a match through
 * {@link #bind}.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class SearchBoxController {

    private static final PseudoClass NO_MATCH = PseudoClass.getPseudoClass("no-match");
    private static final Duration SEARCH_DEBOUNCE = Duration.millis(300);

    @FXML
    private VBox root;
    @FXML
    private TextField searchField;
    @FXML
    private Button searchPreviousButton;
    @FXML
    private Button searchNextButton;
    @FXML
    private Label searchStatusLabel;

    private final PauseTransition searchDebounce = new PauseTransition(SEARCH_DEBOUNCE);
    private final SearchService searchService = new SearchService();
    private final ChangeListener<NetworkSearchIndex.State> indexStateListener = (_, _, _) -> updateIndexState();
    // the cached index is mutated in place by NetworkSearchIndex.refreshBuses() (see MainController) after a
    // topology change, which doesn't touch searchIndexStateProperty (it stays READY throughout) - so a query
    // currently in progress needs its own nudge to pick up buses added/removed/invalidated by that change
    private final ChangeListener<Instant> updateListener = (_, _, _) -> refreshIfSearching();

    private MainModel mainModel;
    private SceneModel sceneModel;
    private Set<NetworkSearch.Kind> kinds = NetworkSearch.ALL_KINDS;
    private Consumer<Identifiable<?>> onMatchSelected;
    private Runnable onNoMatch = () -> { };
    private List<Identifiable<?>> matches = List.of();
    private boolean approximateMatches;
    private int matchIndex = -1;
    // whether the pending search's result is revealed (onMatchSelected), false for a mere refresh after a network
    // update: revealing again would move the view back to the match, e.g. away from a diagram where a switch was
    // just clicked
    private boolean revealResult;

    @FXML
    private void initialize() {
        searchDebounce.setOnFinished(_ -> runSearch(searchField.getText(), true));
        searchField.textProperty().addListener((_, _, _) -> searchDebounce.playFromStart());
        // resolved here, on the FX thread, since resolving reads the network (see NetworkSearchIndex.Candidates)
        searchService.setOnSucceeded(_ -> onSearchResult(searchService.getValue().resolve()));
        searchService.setOnFailed(_ -> {
            UnexpectedErrors.report(searchService.getException());
            onSearchResult(new NetworkSearchIndex.Result(List.of(), false));
        });
    }

    /**
     * @param sceneModel      its network, read fresh on each search, is searched via its shared index
     * @param onMatchSelected called with the current match whenever it changes (initial search, previous, next)
     */
    public void bind(SceneModel sceneModel, Consumer<Identifiable<?>> onMatchSelected) {
        bind(sceneModel, NetworkSearch.ALL_KINDS, onMatchSelected);
    }

    /**
     * @param sceneModel      its network, read fresh on each search, is searched via its shared index: a separate
     *                        window's, not the main window's selected one
     * @param kinds           the equipment kinds this view can match (substations/voltage levels should normally
     *                        stay included so a container match can still be revealed)
     * @param onMatchSelected called with the current match whenever it changes (initial search, previous, next)
     */
    public void bind(SceneModel sceneModel, Set<NetworkSearch.Kind> kinds, Consumer<Identifiable<?>> onMatchSelected) {
        MainModel mainModel = sceneModel.getMainModel();
        this.sceneModel = sceneModel;
        if (this.mainModel != null) {
            this.mainModel.searchIndexStateProperty().removeListener(indexStateListener);
            this.mainModel.updateProperty().removeListener(updateListener);
        }
        this.mainModel = mainModel;
        this.kinds = kinds;
        this.onMatchSelected = onMatchSelected;
        searchField.setPromptText(Messages.get("network.search.prompt", promptKindsLabel(kinds)));
        mainModel.searchIndexStateProperty().addListener(indexStateListener);
        mainModel.updateProperty().addListener(updateListener);
        updateIndexState();
    }

    private static String promptKindsLabel(Set<NetworkSearch.Kind> kinds) {
        return List.of(NetworkSearch.Kind.SUBSTATION, NetworkSearch.Kind.VOLTAGE_LEVEL, NetworkSearch.Kind.BUS, NetworkSearch.Kind.CONFIGURED_BUS,
                        NetworkSearch.Kind.GENERATOR, NetworkSearch.Kind.BATTERY, NetworkSearch.Kind.SHUNT_COMPENSATOR, NetworkSearch.Kind.STATIC_VAR_COMPENSATOR,
                        NetworkSearch.Kind.VSC_CONVERTER_STATION, NetworkSearch.Kind.LCC_CONVERTER_STATION, NetworkSearch.Kind.LOAD,
                        NetworkSearch.Kind.LINE, NetworkSearch.Kind.TRANSFORMER, NetworkSearch.Kind.TIE_LINE, NetworkSearch.Kind.BOUNDARY_LINE,
                        NetworkSearch.Kind.HVDC_LINE, NetworkSearch.Kind.BUSBAR_SECTION, NetworkSearch.Kind.GROUND)
                .stream()
                .filter(kinds::contains)
                .map(kind -> Messages.get(pluralKindMessageKey(kind)))
                .collect(Collectors.joining(" / "));
    }

    private static String pluralKindMessageKey(NetworkSearch.Kind kind) {
        return switch (kind) {
            case SUBSTATION -> "desktop.common.equipment.substation.plural";
            case VOLTAGE_LEVEL -> "desktop.common.equipment.voltageLevel.plural";
            case BUS -> "desktop.common.equipment.bus.plural";
            case CONFIGURED_BUS -> "desktop.common.equipment.configuredBus.plural";
            case GENERATOR -> "desktop.common.equipment.generator.plural";
            case BATTERY -> "desktop.common.equipment.battery.plural";
            case SHUNT_COMPENSATOR -> "desktop.common.equipment.shuntCompensator.plural";
            case STATIC_VAR_COMPENSATOR -> "desktop.common.equipment.staticVarCompensator.plural";
            case VSC_CONVERTER_STATION -> "desktop.common.equipment.vscConverterStation.plural";
            case LCC_CONVERTER_STATION -> "desktop.common.equipment.lccConverterStation.plural";
            case LOAD -> "desktop.common.equipment.load.plural";
            case LINE -> "desktop.common.equipment.line.plural";
            case TRANSFORMER -> "desktop.common.equipment.transformer.plural";
            case TIE_LINE -> "desktop.common.equipment.tieLine.plural";
            case BOUNDARY_LINE -> "desktop.common.equipment.boundaryLine.plural";
            case HVDC_LINE -> "desktop.common.equipment.hvdcLine.plural";
            case BUSBAR_SECTION -> "desktop.common.equipment.busbarSection.plural";
            case GROUND -> "desktop.common.equipment.ground.plural";
        };
    }

    /**
     * @param onNoMatch called whenever the search no longer has a current match: query cleared, nothing found, or
     *                  the index being rebuilt
     */
    public void setOnNoMatch(Runnable onNoMatch) {
        this.onNoMatch = onNoMatch;
    }

    /**
     * Hides this search box - used when a table embedded in
     * {@link com.powsybl.powsybldesktop.network.SubstationsController} gets filtered to one substation/voltage
     * level, where searching the whole network from there would be redundant.
     */
    public void hide() {
        root.setVisible(false);
        root.setManaged(false);
    }

    /**
     * Whether a search is still to come or running: typed but debounced, or computing in the background. FX thread.
     */
    public boolean isSearching() {
        return searchDebounce.getStatus() == Animation.Status.RUNNING || searchService.isRunning();
    }

    public void dispose() {
        searchDebounce.stop();
        searchService.cancel();
        if (mainModel != null) {
            mainModel.searchIndexStateProperty().removeListener(indexStateListener);
            mainModel.updateProperty().removeListener(updateListener);
        }
    }

    // the index state is the selected network's: a separate window showing another network (of the same root
    // network, see SceneModel) has its index from when it was selected, built or still building
    private boolean isIndexBuilding() {
        Network network = sceneModel.getNetwork();
        if (network == null || network == mainModel.getNetwork()) {
            return mainModel.searchIndexStateProperty().getValue() == NetworkSearchIndex.State.BUILDING;
        }
        NetworkStudy study = mainModel.getStudy(network);
        return study.getSearchIndex(network) == null && study.isSearchIndexBuilding(network);
    }

    private void updateIndexState() {
        boolean building = isIndexBuilding();
        searchField.setDisable(building);
        if (building) {
            matches = List.of();
            approximateMatches = false;
            matchIndex = -1;
            searchPreviousButton.setDisable(true);
            searchNextButton.setDisable(true);
            searchStatusLabel.setText(Messages.get("network.search.indexing"));
            onNoMatch.run();
        } else {
            // re-runs whatever query is currently typed, now that the index is ready (or reflects a failed build)
            runSearch(searchField.getText(), true);
        }
    }

    // no-op while no query is typed - nothing to refresh, and re-running an empty query would be wasted work
    // on every topology change even when this search box isn't being used
    private void refreshIfSearching() {
        String query = searchField.getText();
        if (query != null && !query.isBlank()) {
            runSearch(query, false);
        }
    }

    private void runSearch(String query, boolean reveal) {
        if (isIndexBuilding()) {
            return;
        }
        // a refresh superseding a search still running keeps that search's reveal
        revealResult = reveal || revealResult && searchService.isRunning();
        if (query == null || query.isBlank()) {
            searchService.cancel();
            onSearchResult(new NetworkSearchIndex.Result(List.of(), false));
            return;
        }
        Network network = sceneModel.getNetwork();
        NetworkSearchIndex index = network == null ? null : mainModel.getStudy(network).getSearchIndex(network);
        if (index == null) {
            onSearchResult(new NetworkSearchIndex.Result(List.of(), false));
            return;
        }
        searchService.setQuery(query.trim());
        searchService.setIndex(index);
        searchService.restart();
    }

    private void onSearchResult(NetworkSearchIndex.Result result) {
        // by id: a topology change replaces bus objects
        String currentId = matchIndex < 0 ? null : matches.get(matchIndex).getId();
        matches = result.matches();
        approximateMatches = result.approximate();
        int kept = revealResult ? -1 : IntStream.range(0, matches.size()).filter(i -> matches.get(i).getId().equals(currentId)).findFirst().orElse(-1);
        matchIndex = matches.isEmpty() ? -1 : Math.max(kept, 0);
        updateStatus();
        if (matches.isEmpty()) {
            onNoMatch.run();
        } else if (revealResult) {
            onMatchSelected.accept(matches.get(matchIndex));
        }
    }

    @FXML
    private void onSearchNext() {
        if (matches.isEmpty()) {
            return;
        }
        matchIndex = (matchIndex + 1) % matches.size();
        updateStatus();
        onMatchSelected.accept(matches.get(matchIndex));
    }

    @FXML
    private void onSearchPrevious() {
        if (matches.isEmpty()) {
            return;
        }
        matchIndex = (matchIndex - 1 + matches.size()) % matches.size();
        updateStatus();
        onMatchSelected.accept(matches.get(matchIndex));
    }

    private void updateStatus() {
        boolean noQuery = searchField.getText() == null || searchField.getText().isBlank();
        boolean hasMatches = !matches.isEmpty();
        searchPreviousButton.setDisable(!hasMatches);
        searchNextButton.setDisable(!hasMatches);
        searchField.pseudoClassStateChanged(NO_MATCH, !noQuery && !hasMatches);
        if (noQuery) {
            searchStatusLabel.setText(null);
        } else if (!hasMatches) {
            searchStatusLabel.setText(Messages.get("network.search.noMatch"));
        } else {
            Identifiable<?> current = matches.get(matchIndex);
            String status = Messages.get("network.search.match", matchIndex + 1, matches.size(),
                    Messages.get(kindMessageKey(current)), current.getOptionalName().orElse(current.getId()));
            if (approximateMatches) {
                status += " " + Messages.get("network.search.approximate");
            }
            searchStatusLabel.setText(status);
        }
    }

    private static String kindMessageKey(Identifiable<?> identifiable) {
        return switch (NetworkSearch.kindOf(identifiable)) {
            case SUBSTATION -> "desktop.common.equipment.substation";
            case VOLTAGE_LEVEL -> "desktop.common.equipment.voltageLevel";
            case BUS -> "desktop.common.equipment.bus";
            // kindOf() never actually returns CONFIGURED_BUS (both bus kinds are the same Bus type - see its
            // own javadoc), but the switch must stay exhaustive over every Kind constant
            case CONFIGURED_BUS -> "desktop.common.equipment.bus";
            case GENERATOR -> "desktop.common.equipment.generator";
            case BATTERY -> "desktop.common.equipment.battery";
            case SHUNT_COMPENSATOR -> "desktop.common.equipment.shuntCompensator";
            case STATIC_VAR_COMPENSATOR -> "desktop.common.equipment.staticVarCompensator";
            case VSC_CONVERTER_STATION -> "desktop.common.equipment.vscConverterStation";
            case LCC_CONVERTER_STATION -> "desktop.common.equipment.lccConverterStation";
            case LOAD -> "desktop.common.equipment.load";
            case LINE -> "desktop.common.equipment.line";
            case TRANSFORMER -> "desktop.common.equipment.transformer";
            case TIE_LINE -> "desktop.common.equipment.tieLine";
            case BOUNDARY_LINE -> "desktop.common.equipment.boundaryLine";
            case HVDC_LINE -> "desktop.common.equipment.hvdcLine";
            case BUSBAR_SECTION -> "desktop.common.equipment.busbarSection";
            case GROUND -> "desktop.common.equipment.ground";
        };
    }

    private final class SearchService extends Service<NetworkSearchIndex.Candidates> {
        private String query;
        private NetworkSearchIndex index;

        void setQuery(String query) {
            this.query = query;
        }

        void setIndex(NetworkSearchIndex index) {
            this.index = index;
        }

        @Override
        protected Task<NetworkSearchIndex.Candidates> createTask() {
            String currentQuery = query;
            NetworkSearchIndex currentIndex = index;
            Set<NetworkSearch.Kind> currentKinds = kinds;
            return new Task<>() {
                @Override
                protected NetworkSearchIndex.Candidates call() {
                    return currentIndex.searchCandidates(currentQuery, currentKinds);
                }
            };
        }
    }
}
