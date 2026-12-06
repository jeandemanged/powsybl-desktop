/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.contingency;

import com.google.re2j.PatternSyntaxException;
import com.powsybl.commons.PowsyblException;
import com.powsybl.contingency.Contingency;
import com.powsybl.contingency.list.AbstractEquipmentCriterionContingencyList;
import com.powsybl.contingency.list.ContingencyList;
import com.powsybl.contingency.list.DefaultContingencyList;
import com.powsybl.contingency.list.ListOfContingencyLists;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.contingency.ContingencyElements;
import com.powsybl.powsybldesktop.contingency.ContingencyListKind;
import com.powsybl.powsybldesktop.contingency.ContingencyListsIO;
import com.powsybl.powsybldesktop.contingency.ContingencyNames;
import com.powsybl.powsybldesktop.core.CoalescedNetworkComputation;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.controls.FileChooserPreferences;
import com.powsybl.powsybldesktop.ui.controls.TableAutoFitLimiter;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SceneView;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Two-pane view: a left list of the current root network's {@link ContingencyList} sub-lists (editable via an inline
 * form beneath it) and a right table of the {@link Contingency} instances that {@code ListOfContingencyLists}
 * aggregate resolves to, with a validity indicator ({@link ContingencyElements#isValid}): the count
 * of invalid ones next to its title, and a filter showing all, the valid or the invalid ones. Its name and elements
 * columns are fitted to their content on every refresh (JavaFX fits them only once, when first shown, often with no
 * rows yet), the elements one taking the width left so that the validity column stays at the right edge.
 * <p>
 * The right-pane table is refreshed by listening to each visited network's contingency-list collection and to each
 * list's enabled flag, so no mutation site has to refresh it. {@link com.powsybl.powsybldesktop.utils.ListenerManager}
 * has no way to detach a single listener when switching networks, so a stale listener stays per network visited:
 * harmless, since {@link #refreshInstantiatedTable()} always reads the current network's lists.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class ContingenciesController extends AbstractDisposableController implements SceneView {

    private static final Logger LOGGER = LoggerFactory.getLogger(ContingenciesController.class);

    @FXML
    private MenuButton addMenuButton;

    @FXML
    private Button removeButton;

    @FXML
    private Button importButton;

    @FXML
    private Button exportButton;

    @FXML
    ListView<ContingencyList> contingencyListsListView;

    @FXML
    private StackPane formHost;

    @FXML
    private Label instantiatedTitleLabel;

    @FXML
    Label invalidCountLabel;

    @FXML
    private ToggleGroup validityFilterToggleGroup;

    @FXML
    ToggleButton showValidToggle;

    @FXML
    ToggleButton showInvalidToggle;

    @FXML
    TableView<Contingency> contingenciesTableView;

    @FXML
    private TableColumn<Contingency, String> nameColumn;

    @FXML
    private TableColumn<Contingency, String> elementsColumn;

    @FXML
    private TableColumn<Contingency, Boolean> validColumn;

    private SceneModel sceneModel;
    private MainModel mainModel;
    private Network network;
    private Set<String> validContingencyIds = Set.of();
    private final ObservableList<Contingency> instantiated = FXCollections.observableArrayList();
    private final FilteredList<Contingency> shown = new FilteredList<>(instantiated);
    // The enabled/disabled flag itself lives in NetworkStudy (contingencyListEnabledProperty), since the security
    // analysis run in MainController needs it too - this just tracks, by identity, which lists this controller
    // has already attached its refreshInstantiatedTable listener to, so re-fetching the same property (e.g. from
    // the cell factory) doesn't pile up duplicate listeners.
    private final Set<ContingencyList> listenedEnabledLists = Collections.newSetFromMap(new IdentityHashMap<>());
    // Suppresses showForm() re-entering (and tearing down/rebuilding the currently open form) when the
    // selectedItemProperty change it's about to react to was itself caused by one of that form's own edits
    // (see showForm's onReplace) rather than a genuine user selection change.
    private boolean applyingReplace;

    // Off the FX thread: evaluating the criterion lists and checking every contingency against the network take seconds
    // on a large network (a million contingencies or more), after every edit of a list. Set with the scene model.
    private CoalescedNetworkComputation<Instantiated> refresh;

    @FXML
    private void initialize() {
        for (ContingencyListKind kind : ContingencyListKind.values()) {
            MenuItem item = new MenuItem(kind.label());
            item.setOnAction(_ -> addContingencyList(kind));
            addMenuButton.getItems().add(item);
        }
        removeButton.disableProperty().bind(contingencyListsListView.getSelectionModel().selectedItemProperty().isNull());
        contingencyListsListView.setCellFactory(CheckBoxListCell.forListView(this::enabledProperty, new StringConverter<>() {
            @Override
            public String toString(ContingencyList item) {
                return item == null ? "" : ContingencyListKind.labelFor(item) + " — " + displayName(item);
            }

            @Override
            public ContingencyList fromString(String string) {
                throw new UnsupportedOperationException();
            }
        }));
        contingencyListsListView.getSelectionModel().selectedItemProperty().addListener((_, _, newValue) -> showForm(newValue));

        SortedList<Contingency> sorted = new SortedList<>(shown);
        sorted.comparatorProperty().bind(contingenciesTableView.comparatorProperty());
        contingenciesTableView.setItems(sorted);
        TableAutoFitLimiter.fill(elementsColumn);
        invalidCountLabel.managedProperty().bind(invalidCountLabel.visibleProperty());
        validityFilterToggleGroup.selectedToggleProperty().addListener((_, oldToggle, newToggle) -> {
            // clicking the selected toggle would otherwise leave none selected
            if (newToggle == null) {
                oldToggle.setSelected(true);
            } else {
                shown.setPredicate(validityFilter(newToggle));
            }
        });

        nameColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(ContingencyNames.displayName(cellData.getValue(), network)));
        elementsColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(ContingencyNames.elementsSummary(cellData.getValue(), network)));
        validColumn.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(validContingencyIds.contains(cellData.getValue().getId())));
        validColumn.setCellFactory(_ -> new TableCell<>() {
            private final FontIcon icon = new FontIcon();

            @Override
            protected void updateItem(Boolean value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setGraphic(null);
                } else {
                    // a green check or a red cross, see styles.css
                    icon.setIconLiteral(value ? "mdi2c-check-bold" : "mdi2c-close-thick");
                    icon.getStyleClass().removeAll("contingency-valid", "contingency-invalid");
                    icon.getStyleClass().add(value ? "contingency-valid" : "contingency-invalid");
                    setGraphic(icon);
                }
            }
        });
    }

    @Override
    public void setSceneModel(SceneModel sceneModel) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        this.mainModel = sceneModel.getMainModel();
        refresh = new CoalescedNetworkComputation<>(mainModel, target -> {
            List<ContingencyList> enabledLists = mainModel.getStudy(target).getContingencyLists().stream()
                    .filter(list -> enabledProperty(list).get())
                    .toList();
            return () -> instantiate(target, enabledLists);
        }, (_, result) -> showInstantiated(result));
        listenerManager.listen(sceneModel.networkProperty(), (_, _, newValue) -> refreshForNetwork(newValue));
        refreshForNetwork(sceneModel.getNetwork());
    }

    private void refreshForNetwork(Network selectedNetwork) {
        // contingency lists belong to the root network (the one a security analysis runs on), never a subnetwork
        Network newNetwork = selectedNetwork == null ? null : selectedNetwork.getNetwork();
        if (newNetwork != null && newNetwork == this.network) {
            return;
        }
        this.network = newNetwork;
        boolean hasNetwork = newNetwork != null;
        addMenuButton.setDisable(!hasNetwork);
        importButton.setDisable(!hasNetwork);
        exportButton.setDisable(!hasNetwork);
        contingencyListsListView.setItems(hasNetwork ? mainModel.getStudy(newNetwork).getContingencyLists() : FXCollections.observableArrayList());
        if (hasNetwork) {
            // Leaked on every network visited (ListenerManager can't detach a single listener), but harmless:
            // a stale listener on a since-abandoned network's list just triggers a same-network no-op refresh
            // here, since refreshInstantiatedTable() always reads mainModel.getStudy(this.network).getContingencyLists() -
            // and it's what makes every mutation (add/remove/import/a form's onReplace) redraw the right pane
            // without each of those call sites needing to remember to call refreshInstantiatedTable() itself.
            listenerManager.listen(mainModel.getStudy(newNetwork).getContingencyLists(), _ -> refreshInstantiatedTable());
        }
        showForm(null);
        // the previous network's contingencies, not to be shown under this one while its own are computed
        clearInstantiated();
        refreshInstantiatedTable();
    }

    private Predicate<Contingency> validityFilter(Toggle toggle) {
        if (toggle == showValidToggle) {
            return contingency -> validContingencyIds.contains(contingency.getId());
        }
        if (toggle == showInvalidToggle) {
            return contingency -> !validContingencyIds.contains(contingency.getId());
        }
        return null;
    }

    private void refreshInstantiatedTable() {
        if (refresh == null) {
            return;
        }
        if (network == null) {
            refresh.cancel();
            clearInstantiated();
            return;
        }
        refresh.request(network);
    }

    private void clearInstantiated() {
        validContingencyIds = Set.of();
        instantiated.clear();
        instantiatedTitleLabel.setText(Messages.get("contingencies.instantiated.title"));
        invalidCountLabel.setVisible(false);
    }

    // whether the instantiated contingencies are being computed; for a test to wait for them
    boolean refreshing() {
        return refresh != null && refresh.isPending();
    }

    private void showInstantiated(Instantiated result) {
        if (result.network() != network) {
            return;
        }
        // before the rows, which the filter reads it for
        validContingencyIds = result.validIds();
        instantiated.setAll(result.contingencies());
        instantiatedTitleLabel.setText(Messages.get("contingencies.instantiated.title.count", result.contingencies().size()));
        long invalidCount = result.contingencies().size() - validContingencyIds.size();
        invalidCountLabel.setText(Messages.get("contingencies.invalid.count", invalidCount));
        invalidCountLabel.setVisible(invalidCount > 0);
        TableAutoFitLimiter.fitToContent(contingenciesTableView);
    }

    /**
     * The contingencies of the enabled lists, deduplicated, and the ids of the valid ones.
     */
    private record Instantiated(Network network, List<Contingency> contingencies, Set<String> validIds) {
    }

    // The valid ones deduplicated on their own first, as an analysis does (which is given those only): their ids are
    // then the analysis'. The invalid ones follow, an id taken by a valid one renamed.
    private static Instantiated instantiate(Network network, List<ContingencyList> lists) {
        Map<Boolean, List<Contingency>> byValidity = lists.stream()
                .flatMap(list -> contingenciesOf(list, network))
                .collect(Collectors.partitioningBy(contingency -> ContingencyElements.isValid(contingency, network)));
        List<Contingency> valid = ContingencyNames.deduplicate(byValidity.get(true));
        List<Contingency> contingencies = ContingencyNames.deduplicate(Stream.concat(valid.stream(), byValidity.get(false).stream()).toList());
        Set<String> validIds = valid.stream().map(Contingency::getId).collect(Collectors.toSet());
        return new Instantiated(network, contingencies, validIds);
    }

    private BooleanProperty enabledProperty(ContingencyList list) {
        BooleanProperty property = mainModel.getStudy(network).contingencyListEnabledProperty(list);
        if (listenedEnabledLists.add(list)) {
            // the property is held by NetworkStudy and outlives this view
            listenerManager.listen(property, (_, _, _) -> refreshInstantiatedTable());
        }
        return property;
    }

    // an explicit list's invalid contingencies too, shown as such
    private static Stream<Contingency> contingenciesOf(ContingencyList list, Network network) {
        try {
            return ContingencyElements.contingenciesWithInvalid(list, network).stream();
        } catch (PowsyblException | IllegalArgumentException | PatternSyntaxException e) {
            // criteria are only evaluated here: an imported list the form would have rejected (see
            // CriterionListFormController.checkEvaluable) is skipped rather than leaving the whole table stale
            LOGGER.warn("Contingency list '{}' could not be evaluated: {}", list.getName(), e.toString());
            return Stream.empty();
        }
    }

    private void addContingencyList(ContingencyListKind kind) {
        if (network == null) {
            return;
        }
        ContingencyList created = kind.createDefault("");
        mainModel.getStudy(network).getContingencyLists().add(created);
        contingencyListsListView.getSelectionModel().select(created);
    }

    @FXML
    private void onRemove() {
        ContingencyList selected = contingencyListsListView.getSelectionModel().getSelectedItem();
        if (selected == null || network == null) {
            return;
        }
        mainModel.getStudy(network).getContingencyLists().remove(selected);
        listenedEnabledLists.remove(selected);
    }

    // Mutating the network's ObservableList (bound directly to contingencyListsListView's items) re-fires the
    // selection listener with the replacement object at the same index - applyingReplace suppresses that
    // re-entrant call from tearing down and rebuilding the very form that triggered it (which would otherwise
    // lose any in-progress local UI state, e.g. the selected row in DefaultContingencyListFormController's
    // nested elements table); the ContingencyList[] cell tracks the current object across repeated edits from
    // the same still-open form instance, since indexOf needs to find whatever was set last, not the original.
    private void showForm(ContingencyList selected) {
        if (applyingReplace) {
            return;
        }
        formHost.getChildren().clear();
        if (selected == null || network == null) {
            return;
        }
        ContingencyList[] current = {selected};
        Consumer<ContingencyList> onReplace = replacement -> {
            if (replace(current[0], replacement)) {
                current[0] = replacement;
            }
        };
        if (selected instanceof DefaultContingencyList defaultList) {
            formHost.getChildren().add(loadDefaultForm(defaultList, onReplace));
        } else if (selected instanceof AbstractEquipmentCriterionContingencyList criterionList) {
            ContingencyListKind kind = ContingencyListKind.of(criterionList).orElse(null);
            if (kind == null) {
                formHost.getChildren().add(unsupportedLabel(selected));
            } else {
                formHost.getChildren().add(loadCriterionForm(kind, criterionList, onReplace));
            }
        } else {
            formHost.getChildren().add(unsupportedLabel(selected));
        }
    }

    private boolean replace(ContingencyList previous, ContingencyList replacement) {
        List<ContingencyList> lists = mainModel.getStudy(network).getContingencyLists();
        int index = lists.indexOf(previous);
        if (index < 0) {
            return false;
        }
        mainModel.getStudy(network).transferContingencyListEnabled(previous, replacement);
        if (listenedEnabledLists.remove(previous)) {
            listenedEnabledLists.add(replacement);
        }
        // not when another list was selected meanwhile: a form's pending edit is committed when its field
        // loses focus, which happens as the form is torn down for the newly selected list
        boolean wasSelected = contingencyListsListView.getSelectionModel().getSelectedItem() == previous;
        applyingReplace = true;
        try {
            lists.set(index, replacement);
            // a replace change can clear the ListView selection, which would leave Remove disabled
            if (wasSelected) {
                contingencyListsListView.getSelectionModel().select(index);
            }
        } finally {
            applyingReplace = false;
        }
        return true;
    }

    private Node loadDefaultForm(DefaultContingencyList list, Consumer<ContingencyList> onReplace) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("default-contingency-list-form.fxml"), Messages.bundle());
            Node node = loader.load();
            DefaultContingencyListFormController controller = loader.getController();
            controller.setContingencyList(list, mainModel, network, onReplace);
            return node;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Node loadCriterionForm(ContingencyListKind kind, AbstractEquipmentCriterionContingencyList list, Consumer<ContingencyList> onReplace) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("criterion-list-form.fxml"), Messages.bundle());
            Node node = loader.load();
            CriterionListFormController controller = loader.getController();
            controller.setContingencyList(kind, list, onReplace);
            return node;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Label unsupportedLabel(ContingencyList list) {
        Label label = new Label(Messages.get("contingencies.unsupportedType", list.getType()));
        label.setWrapText(true);
        return label;
    }

    private static String displayName(ContingencyList list) {
        return list.getName().isBlank() ? Messages.get("contingencies.unnamed") : list.getName();
    }

    @Override
    public void dispose() {
        if (refresh != null) {
            refresh.cancel();
        }
        super.dispose();
    }

    @FXML
    private void onImport() {
        if (network == null) {
            return;
        }
        FileChooser fileChooser = new FileChooser();
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Messages.get("networks.file.supportedFiles", "json"), "*.json"));
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Messages.get("networks.file.allFiles"), "*.*"));
        FileChooserPreferences.applyLastDirectory(fileChooser);
        File selectedFile = fileChooser.showOpenDialog(contingencyListsListView.getScene().getWindow());
        if (selectedFile == null) {
            return;
        }
        FileChooserPreferences.saveLastDirectory(selectedFile);
        try {
            ContingencyList loaded = ContingencyListsIO.read(selectedFile.toPath());
            ObservableList<ContingencyList> target = mainModel.getStudy(network).getContingencyLists();
            if (loaded instanceof ListOfContingencyLists listOfLists) {
                target.addAll(listOfLists.getContingencyLists());
            } else {
                target.add(loaded);
            }
        } catch (IOException e) {
            LOGGER.error(e.toString(), e);
        }
    }

    @FXML
    private void onExport() {
        if (network == null) {
            return;
        }
        FileChooser fileChooser = new FileChooser();
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Messages.get("networks.file.supportedFiles", "json"), "*.json"));
        FileChooserPreferences.applyLastDirectory(fileChooser);
        File selectedFile = fileChooser.showSaveDialog(contingencyListsListView.getScene().getWindow());
        if (selectedFile == null) {
            return;
        }
        FileChooserPreferences.saveLastDirectory(selectedFile);
        try {
            ContingencyListsIO.write(new ListOfContingencyLists(network.getNameOrId(), mainModel.getStudy(network).getContingencyLists()), selectedFile.toPath());
        } catch (IOException e) {
            LOGGER.error(e.toString(), e);
        }
    }
}
