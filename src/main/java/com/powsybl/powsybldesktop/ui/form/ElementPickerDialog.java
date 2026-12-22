/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.form;

import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.AbstractNetworkTask;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.network.ElementCandidate;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Picks elements among candidates: a searchable checklist, without the ones already picked, filtered by kind when there
 * are several. Made for a large network's candidates (a node-breaker network has over a million, switches mostly):
 * <ul>
 *   <li>they can be loaded off the FX thread ({@link #fromNetwork}), the dialog showing it is loading meanwhile;</li>
 *   <li>each candidate's text is lower-cased once, not on every search;</li>
 *   <li>the search applies once the typing pauses, when there are more than {@link #INSTANT_FILTER_MAX} candidates;</li>
 *   <li>kinds can be hidden until the user asks for them (switches, for a contingency's elements).</li>
 * </ul>
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class ElementPickerDialog extends TabDialog<List<String>> {

    private static final Logger LOGGER = LoggerFactory.getLogger(ElementPickerDialog.class);

    static final int INSTANT_FILTER_MAX = 20_000;
    private static final Duration SEARCH_DELAY = Duration.millis(200);

    /**
     * A candidate, with what the search reads and whether it is checked.
     */
    record Entry(ElementCandidate candidate, String searchText, BooleanProperty checked) {
        Entry(ElementCandidate candidate) {
            this(candidate, (candidate.id() + '\n' + candidate.name() + '\n' + candidate.kind()).toLowerCase(Locale.ROOT), new SimpleBooleanProperty());
        }
    }

    private final Set<String> kindsHiddenByDefault;
    private final ObservableList<Entry> entries = FXCollections.observableArrayList();
    private final FilteredList<Entry> shown = new FilteredList<>(entries);
    private final PauseTransition searchDelay = new PauseTransition(SEARCH_DELAY);
    private Service<List<ElementCandidate>> loadService;
    final TextField searchField = new TextField();
    // a check box per kind of the candidates, once known; none when there's only one
    final Map<String, CheckBox> kindCheckBoxes = new LinkedHashMap<>();
    final ListView<Entry> listView = new ListView<>();
    final Button selectShownButton = new Button(Messages.get("desktop.common.picker.selectShown"));
    private final Button unselectShownButton = new Button(Messages.get("desktop.common.picker.unselectShown"));
    private final FlowPane kindsRow;

    /**
     * Picks among {@code candidates}, already computed.
     */
    public ElementPickerDialog(SceneModel sceneModel, String title, List<ElementCandidate> candidates, Set<String> excludedIds) {
        this(sceneModel, title, Set.of());
        display(prepare(candidates, excludedIds));
    }

    /**
     * Picks among the candidates {@code loader}'s task computes, off the FX thread: see {@link #fromNetwork}. The
     * candidates of the kinds {@code kindsHiddenByDefault} are only shown once the user picks their kind, unless there
     * are no others.
     */
    public ElementPickerDialog(SceneModel sceneModel, String title, Supplier<? extends Task<List<ElementCandidate>>> loader, Set<String> excludedIds,
                               Set<String> kindsHiddenByDefault) {
        this(sceneModel, title, kindsHiddenByDefault);
        setLoading(true);
        listView.setPlaceholder(new Label(Messages.get("desktop.common.picker.loading")));
        loadService = new Service<>() {
            @Override
            protected Task<List<ElementCandidate>> createTask() {
                return loader.get();
            }
        };
        // then their entries, made off the FX thread too: they are over a million on a large network
        Service<Prepared> prepareService = new Service<>() {
            @Override
            protected Task<Prepared> createTask() {
                List<ElementCandidate> candidates = loadService.getValue();
                return new Task<>() {
                    @Override
                    protected Prepared call() {
                        return prepare(candidates, excludedIds);
                    }
                };
            }
        };
        loadService.setOnSucceeded(_ -> prepareService.start());
        loadService.setOnFailed(_ -> loadFailed(loadService.getException()));
        prepareService.setOnSucceeded(_ -> display(prepareService.getValue()));
        prepareService.setOnFailed(_ -> loadFailed(prepareService.getException()));
        // the user may close it before the candidates are loaded
        setOnHidden(() -> {
            loadService.cancel();
            prepareService.cancel();
        });
        loadService.start();
    }

    private ElementPickerDialog(SceneModel sceneModel, String title, Set<String> kindsHiddenByDefault) {
        super(sceneModel, title);
        this.kindsHiddenByDefault = kindsHiddenByDefault;
        searchField.setPromptText(Messages.get("desktop.common.search.prompt"));
        searchField.textProperty().addListener((_, _, _) -> {
            if (entries.size() > INSTANT_FILTER_MAX) {
                searchDelay.playFromStart();
            } else {
                applyFilter();
            }
        });
        searchDelay.setOnFinished(_ -> applyFilter());
        // wrapped: a contingency's candidates are of a dozen kinds
        kindsRow = new FlowPane(12, 6, new Label(Messages.get("desktop.common.picker.kinds")));
        kindsRow.setAlignment(Pos.CENTER_LEFT);
        kindsRow.managedProperty().bind(kindsRow.visibleProperty());
        kindsRow.setVisible(false);
        listView.setItems(shown);
        listView.setPlaceholder(new Label(Messages.get("desktop.common.picker.none")));
        listView.setCellFactory(CheckBoxListCell.forListView(Entry::checked, new StringConverter<>() {
            @Override
            public String toString(Entry entry) {
                return entry == null ? "" : label(entry.candidate());
            }

            @Override
            public Entry fromString(String string) {
                throw new UnsupportedOperationException();
            }
        }));
        selectShownButton.setOnAction(_ -> shown.forEach(entry -> entry.checked().set(true)));
        unselectShownButton.setOnAction(_ -> shown.forEach(entry -> entry.checked().set(false)));
        HBox.setHgrow(searchField, Priority.ALWAYS);
        VBox content = new VBox(8, new HBox(8, searchField, selectShownButton, unselectShownButton), kindsRow, listView);
        VBox.setVgrow(listView, Priority.ALWAYS);
        content.setPrefSize(560, 480);
        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        // not those of a kind unchecked, hidden: checked before, they would be added unseen
        setResultConverter(button -> {
            if (button != ButtonType.OK) {
                return null;
            }
            Predicate<Entry> kindShown = kindShown();
            List<String> picked = entries.stream().filter(entry -> entry.checked().get() && kindShown.test(entry)).map(entry -> entry.candidate().id()).toList();
            return picked.isEmpty() ? null : picked;
        });
    }

    /**
     * A loader of the candidates {@code candidates} reads from {@code network}, as an {@link AbstractNetworkTask}.
     */
    public static Supplier<Task<List<ElementCandidate>>> fromNetwork(MainModel mainModel, Network network,
                                                                    Function<Network, List<ElementCandidate>> candidates) {
        return () -> new AbstractNetworkTask<>(mainModel, network) {
            @Override
            protected List<ElementCandidate> compute() {
                return candidates.apply(network);
            }
        };
    }

    // while loading: nothing to search, pick or confirm
    private void setLoading(boolean loading) {
        for (Node node : List.of(searchField, selectShownButton, unselectShownButton, getDialogPane().lookupButton(ButtonType.OK))) {
            node.setDisable(loading);
        }
    }

    private void loadFailed(Throwable exception) {
        LOGGER.error(exception.toString(), exception);
        listView.setPlaceholder(new Label(Messages.get("desktop.common.picker.loadFailed", exception.getMessage())));
    }

    /**
     * The entries of the candidates not excluded, and their kinds in order.
     */
    private record Prepared(List<Entry> entries, Set<String> kinds) {
    }

    // no FX state read or written: called off the FX thread for a network's candidates
    private static Prepared prepare(List<ElementCandidate> candidates, Set<String> excludedIds) {
        List<Entry> entries = candidates.stream()
                .filter(candidate -> !excludedIds.contains(candidate.id()))
                .map(Entry::new)
                .toList();
        Set<String> kinds = new LinkedHashSet<>();
        entries.forEach(entry -> kinds.add(entry.candidate().kind()));
        return new Prepared(entries, kinds);
    }

    private void display(Prepared prepared) {
        Set<String> kinds = prepared.kinds();
        if (kinds.size() > 1) {
            Set<String> shownKinds = new LinkedHashSet<>(kinds);
            shownKinds.removeAll(kindsHiddenByDefault);
            Set<String> checked = shownKinds.isEmpty() ? kinds : shownKinds;
            for (String kind : kinds) {
                CheckBox checkBox = new CheckBox(kind);
                checkBox.setSelected(checked.contains(kind));
                checkBox.selectedProperty().addListener((_, _, _) -> applyFilter());
                kindCheckBoxes.put(kind, checkBox);
                kindsRow.getChildren().add(checkBox);
            }
            kindsRow.setVisible(true);
        }
        entries.setAll(prepared.entries());
        listView.setPlaceholder(new Label(Messages.get("desktop.common.picker.none")));
        applyFilter();
        setLoading(false);
    }

    private void applyFilter() {
        searchDelay.stop();
        String text = searchField.getText() == null ? "" : searchField.getText().strip().toLowerCase(Locale.ROOT);
        Predicate<Entry> kindShown = kindShown();
        shown.setPredicate(entry -> kindShown.test(entry) && (text.isEmpty() || entry.searchText().contains(text)));
    }

    // whether an entry's kind is checked; every kind when there's only one
    private Predicate<Entry> kindShown() {
        if (kindCheckBoxes.isEmpty()) {
            return _ -> true;
        }
        Set<String> kinds = new HashSet<>();
        kindCheckBoxes.forEach((kind, checkBox) -> {
            if (checkBox.isSelected()) {
                kinds.add(kind);
            }
        });
        return entry -> kinds.contains(entry.candidate().kind());
    }

    static String label(ElementCandidate candidate) {
        String name = candidate.name().equals(candidate.id()) ? candidate.id() : candidate.name() + " (" + candidate.id() + ")";
        return name + " — " + candidate.kind();
    }
}
