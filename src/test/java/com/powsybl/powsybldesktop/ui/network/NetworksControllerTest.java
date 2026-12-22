/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Bus;
import com.powsybl.iidm.network.Country;
import com.powsybl.iidm.network.Importer;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.NetworkFactory;
import com.powsybl.iidm.network.TopologyKind;
import com.powsybl.iidm.network.VoltageLevel;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.iidm.network.test.FourSubstationsNodeBreakerFactory;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.notification.NotificationStatus;
import com.powsybl.powsybldesktop.ui.controls.DateTimePicker;
import com.powsybl.powsybldesktop.ui.network.NetworksController.ImportChoice;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Await;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class NetworksControllerTest extends AbstractHeadlessApplicationTest {

    private final Network ieee14 = IeeeCdfNetworkFactory.create14();
    private final Network ieee118 = IeeeCdfNetworkFactory.create118();

    private NetworksController controller;
    private MainModel mainModel;
    private SceneModel sceneModel;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/network/networks-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();

        mainModel = new MainModel();
        sceneModel = new SceneModel(mainModel);
        mainModel.addNetwork(ieee14);
        mainModel.addNetwork(ieee118);
        controller.setSceneModel(sceneModel);

        stage.setScene(new Scene(root));
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(controller::dispose);
    }

    @SuppressWarnings("unchecked")
    private TreeView<Network> treeView() {
        return (TreeView<Network>) lookup(".tree-view").queryAs(TreeView.class);
    }

    @SuppressWarnings("unchecked")
    private TableView<Pair<String, String>> networkInfoTable() {
        return (TableView<Pair<String, String>>) lookup("#networkInfoTable").queryAs(TableView.class);
    }

    @SuppressWarnings("unchecked")
    private TreeCell<Network> treeCell(Network network) {
        return lookup(".tree-cell").<TreeCell<Network>>match(cell -> ((TreeCell<Network>) cell).getItem() == network)
                .queryAs(TreeCell.class);
    }

    private Label idCaptionLabel() {
        return lookup("#idCaptionLabel").queryAs(Label.class);
    }

    private TextField idField() {
        return lookup("#idField").queryAs(TextField.class);
    }

    private TextField nameField() {
        return lookup("#nameField").queryAs(TextField.class);
    }

    private Label sourceFormatLabel() {
        return lookup("#sourceFormatLabel").queryAs(Label.class);
    }

    private Label countriesCaptionLabel() {
        return lookup("#countriesCaptionLabel").queryAs(Label.class);
    }

    private Label countriesLabel() {
        return lookup("#countriesLabel").queryAs(Label.class);
    }

    private BorderPane networkDetailsPane() {
        return lookup("#networkDetailsPane").queryAs(BorderPane.class);
    }

    private StackPane noNetworkSelectedPane() {
        return (StackPane) lookup("#noNetworkSelectedPane").queryAs(StackPane.class);
    }

    @Test
    void newNetworkIsCreatedLoadedAndSelected() {
        clickOn("#newNetworkButton");
        DialogPane dialogPane = lookup(".dialog-pane").queryAs(DialogPane.class);
        TextField idField = from(dialogPane).lookup(".text-field").queryAs(TextField.class);
        interact(() -> idField.setText("scratch"));
        clickOn(dialogPane.lookupButton(ButtonType.OK));

        Network created = mainModel.getNetworks().stream().filter(network -> network.getId().equals("scratch")).findFirst().orElseThrow();
        assertEquals(0, created.getSubstationCount());
        assertEquals(created, sceneModel.getNetwork());
    }

    @Test
    void newNetworkRequiresAnId() {
        clickOn("#newNetworkButton");
        DialogPane dialogPane = lookup(".dialog-pane").queryAs(DialogPane.class);
        TextField idField = from(dialogPane).lookup(".text-field").queryAs(TextField.class);
        interact(() -> idField.setText(""));

        assertTrue(dialogPane.lookupButton(ButtonType.OK).isDisabled(), "an id is required");

        clickOn(dialogPane.lookupButton(ButtonType.CANCEL));
        assertEquals(2, mainModel.getNetworks().size());
    }

    private void selectNetwork(Network network) {
        interact(() -> sceneModel.setNetwork(network));
    }

    @Test
    void treeShowsAddedNetworks() {
        TreeView<Network> tree = treeView();
        assertEquals(2, tree.getRoot().getChildren().size());
        assertEquals(ieee14, tree.getRoot().getChildren().getFirst().getValue());
        assertEquals(ieee118, tree.getRoot().getChildren().get(1).getValue());
    }

    @Test
    void clickingATreeCellSelectsThatNetwork() {
        clickOn(ieee118.getNameOrId());

        assertEquals(ieee118, sceneModel.getNetwork());
    }

    @Test
    void copiesIdAndName() {
        clickOn(ieee14.getNameOrId());
        GridPane details = (GridPane) idField().getParent();
        List<Button> copyButtons = details.getChildren().stream()
                .filter(node -> GridPane.getColumnIndex(node) != null && GridPane.getColumnIndex(node) == 2)
                .map(Button.class::cast)
                .toList();
        interact(() -> copyButtons.getFirst().fire());
        assertEquals(ieee14.getId(), clipboardString());
        assertEquals(ieee14.getOptionalName().isPresent(), copyButtons.getLast().isVisible());
    }

    @Test
    void navigatingWithArrowKeysSelectsThatNetwork() {
        clickOn(ieee14.getNameOrId());
        push(KeyCode.DOWN);

        assertEquals(ieee118, sceneModel.getNetwork());
        assertEquals(ieee118.getId(), idField().getText());
    }

    @Test
    void navigateToSelectsMatchingTreeItem() {
        interact(() -> controller.navigateTo(ieee14));

        TreeItem<Network> selected = treeView().getSelectionModel().getSelectedItem();
        assertEquals(ieee14, selected.getValue());
    }

    @Test
    void navigateToNullClearsSelection() {
        interact(() -> controller.navigateTo(ieee14));
        interact(() -> controller.navigateTo(null));

        assertNull(treeView().getSelectionModel().getSelectedItem());
    }

    @Test
    void navigateToDoesNotAccumulateSelection() {
        interact(() -> controller.navigateTo(ieee14));
        interact(() -> controller.navigateTo(ieee118));

        assertEquals(List.of(ieee118), treeView().getSelectionModel().getSelectedItems().stream().map(TreeItem::getValue).toList());
    }

    @Test
    void selectingNetworkShowsIdNameSourceFormatAndCountries() {
        selectNetwork(ieee118);

        assertEquals(ieee118.getId(), idField().getText());
        assertEquals(ieee118.getOptionalName().orElse(""), nameField().getText());
        assertEquals(ieee118.getSourceFormat(), sourceFormatLabel().getText());
        String expectedCountries = ieee118.getCountries().stream()
                .map(Object::toString).sorted().collect(Collectors.joining(", "));
        assertEquals(expectedCountries, countriesLabel().getText());
    }

    @Test
    void captionLabelsStayAtFullWidthWithAVeryLongId() {
        double captionWidthBefore = idCaptionLabel().getWidth();

        Network longIdNetwork = NetworkFactory.findDefault().createNetwork("id-".repeat(100), "test");
        interact(() -> mainModel.addNetwork(longIdNetwork));
        selectNetwork(longIdNetwork);

        // the caption column is locked to its preferred width (GridPane would otherwise shrink it,
        // truncating "ID:" etc., to make room for the long value)
        assertEquals(captionWidthBefore, idCaptionLabel().getWidth());
    }

    @Test
    void selectingNetworkShowsDetailsPaneAndHidesNoSelectionPane() {
        selectNetwork(ieee14);

        assertTrue(networkDetailsPane().isVisible());
        assertFalse(noNetworkSelectedPane().isVisible());
    }

    @Test
    void countriesRowIsHiddenWhenNetworkHasNoCountries() {
        selectNetwork(ieee14);

        assertFalse(countriesCaptionLabel().isVisible());
        assertFalse(countriesLabel().isVisible());
    }

    @Test
    void countriesRowIsShownWhenNetworkHasCountries() {
        // ieee14 is auto-selected on add, so switch away first to make the reselect below
        // an actual property change that triggers a refresh.
        selectNetwork(ieee118);
        interact(() -> ieee14.getSubstationStream().findFirst().orElseThrow().setCountry(Country.FR));

        selectNetwork(ieee14);

        assertTrue(countriesCaptionLabel().isVisible());
        assertTrue(countriesLabel().isVisible());
        assertEquals("FR", countriesLabel().getText());
    }

    @Test
    void switchingNetworksUpdatesNameField() {
        selectNetwork(ieee14);
        interact(() -> ieee14.setName("Fourteen bus"));
        selectNetwork(ieee118);
        selectNetwork(ieee14);

        assertEquals("Fourteen bus", nameField().getText());

        selectNetwork(ieee118);

        assertEquals(ieee118.getOptionalName().orElse(""), nameField().getText());
    }

    private void commit(String fieldId, String text) {
        TextField field = lookup(fieldId).queryAs(TextField.class);
        interact(() -> {
            field.setText(text);
            field.getOnAction().handle(null);
        });
    }

    @Test
    void idIsEditable() {
        selectNetwork(ieee14);
        commit("#idField", "fourteen");
        assertEquals("fourteen", ieee14.getId());
        assertEquals("fourteen", idField().getText());

        // rejected, unchanged: already the id of an object of the network, or blank
        commit("#idField", ieee14.getSubstations().iterator().next().getId());
        assertEquals("fourteen", ieee14.getId());
        assertEquals("fourteen", idField().getText());
        commit("#idField", " ");
        assertEquals("fourteen", ieee14.getId());
    }

    @Test
    void caseDateAndForecastDistanceAreShownAndEditable() {
        selectNetwork(ieee14);
        DateTimePicker caseDatePicker = lookup("#caseDatePicker").queryAs(DateTimePicker.class);
        assertEquals(ieee14.getCaseDate(), caseDatePicker.getValue());
        // shown, not only held: a zone set again used to show blank
        assertEquals(ieee14.getCaseDate().getZone(), ((ComboBox<?>) caseDatePicker.getChildren().getLast()).getSelectionModel().getSelectedItem());
        assertEquals(String.valueOf(ieee14.getForecastDistance()), lookup("#forecastDistanceField").queryAs(TextField.class).getText());
        assertEquals(ieee14.getValidationLevel().name(), lookup("#validationLevelLabel").queryAs(Label.class).getText());

        interact(() -> {
            ((DatePicker) caseDatePicker.getChildren().getFirst()).setValue(LocalDate.of(2026, 10, 26));
            @SuppressWarnings("unchecked")
            Spinner<Integer> hourSpinner = (Spinner<Integer>) caseDatePicker.getChildren().get(1);
            hourSpinner.getValueFactory().setValue(10);
        });
        assertEquals(LocalDate.of(2026, 10, 26), ieee14.getCaseDate().toLocalDate());
        assertEquals(10, ieee14.getCaseDate().getHour());
        commit("#forecastDistanceField", "60");
        assertEquals(60, ieee14.getForecastDistance());

        // rejected, unchanged
        commit("#forecastDistanceField", "soon");
        assertEquals(60, ieee14.getForecastDistance());
    }

    @Test
    void lowerTabsShowStatisticsThenExtensionsThenPropertiesAndAliases() {
        selectNetwork(ieee14);
        interact(() -> {
            ieee14.setProperty("owner", "me");
            mainModel.setUpdate();
        });

        TabPane tabs = lookup("#networkTabPane").queryAs(TabPane.class);
        assertEquals(List.of(Messages.get("networks.tab.statistics"), Messages.get("detail.tab.extensions"), Messages.get("detail.tab.propertiesAndAliases")),
                tabs.getTabs().stream().map(Tab::getText).toList());
        @SuppressWarnings("unchecked")
        TableView<String> properties = (TableView<String>) lookup("#networkPropertiesBox").queryAs(VBox.class).lookup(".table-view");
        assertEquals(List.of("owner"), properties.getItems());
    }

    @Test
    void tableOnlyContainsElementCountsNotIdentityFields() {
        selectNetwork(ieee14);

        List<String> keys = networkInfoTable().getItems().stream().map(Pair::getKey).toList();
        assertFalse(keys.contains("ID"));
        assertFalse(keys.contains("Name"));
        assertFalse(keys.contains("Source format"));
        assertTrue(keys.contains("Substations"));
        assertTrue(keys.contains("Generators"));
    }

    @Test
    void tableStartsWithBusCountsInBusBreakerAndBusView() {
        selectNetwork(ieee14);

        List<Pair<String, String>> rows = networkInfoTable().getItems();
        assertEquals("Buses (Bus/Breaker View)", rows.getFirst().getKey());
        assertEquals("Buses (Bus/Branch View)", rows.get(1).getKey());

        long busBreakerTotal = ieee14.getVoltageLevelStream()
                .flatMap(vl -> vl.getBusBreakerView().getBusStream()).count();
        long busBreakerMainCC = ieee14.getVoltageLevelStream()
                .flatMap(vl -> vl.getBusBreakerView().getBusStream())
                .filter(Bus::isInMainConnectedComponent).count();
        assertEquals(busBreakerTotal + " (" + busBreakerMainCC + " in main connected component)", rows.getFirst().getValue());

        long busViewTotal = ieee14.getVoltageLevelStream()
                .flatMap(vl -> vl.getBusView().getBusStream()).count();
        long busViewMainCC = ieee14.getVoltageLevelStream()
                .flatMap(vl -> vl.getBusView().getBusStream())
                .filter(Bus::isInMainConnectedComponent).count();
        assertEquals(busViewTotal + " (" + busViewMainCC + " in main connected component)", rows.get(1).getValue());
    }

    @Test
    void boundaryLineCountRowShowsPairedAndUnpairedBreakdown() {
        Network networkWithBoundaryLines = EurostagTutorialExample1Factory.createWithTieLine();
        interact(() -> mainModel.addNetwork(networkWithBoundaryLines));
        selectNetwork(networkWithBoundaryLines);

        List<Pair<String, String>> rows = networkInfoTable().getItems();
        String boundaryLinesValue = rows.stream()
                .filter(row -> row.getKey().equals("Boundary Lines"))
                .findFirst().orElseThrow().getValue();
        assertEquals("4 (4 paired in 2 tie lines, 0 unpaired)", boundaryLinesValue);
    }

    private static Network networkWithOneBoundaryLine(String networkId, String pairingKey) {
        Network network = NetworkFactory.findDefault().createNetwork(networkId, "test");
        VoltageLevel voltageLevel = network.newSubstation().setId(networkId + "_S").add()
                .newVoltageLevel().setId(networkId + "_VL").setNominalV(400).setTopologyKind(TopologyKind.BUS_BREAKER).add();
        voltageLevel.getBusBreakerView().newBus().setId(networkId + "_B").add();
        voltageLevel.newBoundaryLine()
                .setId(networkId + "_BL")
                .setP0(0).setQ0(0).setR(1).setX(1).setG(0).setB(0)
                .setPairingKey(pairingKey)
                .setBus(networkId + "_B")
                .add();
        return network;
    }

    @Test
    void tieLineCountRowCountsATieLineStraddlingTwoSubnetworksOnBothSides() {
        Network network1 = networkWithOneBoundaryLine("N1", "PAIR");
        Network network2 = networkWithOneBoundaryLine("N2", "PAIR");
        Network merged = Network.merge("MERGED", network1, network2);
        interact(() -> mainModel.addNetwork(merged));
        selectNetwork(merged.getSubnetwork("N1"));

        List<Pair<String, String>> rows = networkInfoTable().getItems();
        assertEquals("1", rows.stream().filter(row -> row.getKey().equals("Tie Lines")).findFirst().orElseThrow().getValue());
    }

    @Test
    void pressingEnterInNameFieldRenamesNetwork() {
        selectNetwork(ieee14);

        clickOn(nameField());
        interact(nameField()::clear);
        write("My Fourteen Bus Network");
        push(KeyCode.ENTER);

        assertEquals("My Fourteen Bus Network", ieee14.getOptionalName().orElse(null));
    }

    @Test
    void losingFocusOnNameFieldRenamesNetwork() {
        selectNetwork(ieee14);

        clickOn(nameField());
        interact(nameField()::clear);
        write("Renamed on blur");
        interact(() -> networkInfoTable().requestFocus());

        assertEquals("Renamed on blur", ieee14.getOptionalName().orElse(null));
    }

    @Test
    void blankNameIsNotCommitted() {
        interact(() -> ieee14.setName("Original name"));
        selectNetwork(ieee14);

        interact(() -> nameField().setText(""));
        interact(() -> networkInfoTable().requestFocus());

        assertEquals("Original name", ieee14.getOptionalName().orElse(null));
    }

    private Notification importAllAndWait(List<ImportChoice> choices) throws TimeoutException {
        interact(() -> controller.importAll(choices));
        Await.until(() -> mainModel.getNotificationsModel().getNotifications().getLast().status() != NotificationStatus.RUNNING);
        return mainModel.getNotificationsModel().getNotifications().getLast();
    }

    private static ImportChoice xiidmChoice(Path path) {
        return new ImportChoice(path, "IIDM", List.of(Importer.find("XIIDM")));
    }

    @Test
    void importAllImportsEveryNetwork(@TempDir Path dir) throws TimeoutException {
        Path first = dir.resolve("first.xiidm");
        EurostagTutorialExample1Factory.create().write("XIIDM", new Properties(), first);
        Path second = dir.resolve("second.xiidm");
        FourSubstationsNodeBreakerFactory.create().write("XIIDM", new Properties(), second);

        Notification outcome = importAllAndWait(List.of(xiidmChoice(first), xiidmChoice(second)));

        assertEquals(4, mainModel.getNetworks().size(), outcome.status() + " " + outcome.message());
        assertEquals(NotificationStatus.SUCCESS, outcome.status());
        assertTrue(outcome.message().startsWith("All 2 networks imported"), outcome.message());
    }

    @Test
    void importAllKeepsImportingAfterAFailure(@TempDir Path dir) throws IOException, TimeoutException {
        Path first = dir.resolve("first.xiidm");
        EurostagTutorialExample1Factory.create().write("XIIDM", new Properties(), first);
        Path broken = Files.writeString(dir.resolve("broken.xiidm"), "<not-a-network/>");
        Path last = dir.resolve("last.xiidm");
        FourSubstationsNodeBreakerFactory.create().write("XIIDM", new Properties(), last);

        Notification outcome = importAllAndWait(List.of(xiidmChoice(first), xiidmChoice(broken), xiidmChoice(last)));

        assertEquals(4, mainModel.getNetworks().size(), outcome.status() + " " + outcome.message());
        assertEquals(NotificationStatus.ERROR, outcome.status());
        assertTrue(outcome.message().startsWith("2 of 3 networks imported, 1 failed"), outcome.message());
    }

    @Test
    void mergingNetworksWithSharedIdsShowsErrorAndKeepsNetworksIntact() {
        int ieee14Buses = ieee14.getBusBreakerView().getBusStream().toList().size();
        selectNetwork(ieee14);
        interact(() -> treeView().getSelectionModel().select(treeCell(ieee118).getTreeItem()));

        Button mergeButton = lookup("#mergeButton").queryButton();
        assertFalse(mergeButton.isDisabled());
        // fired asynchronously: clickOn didn't reach the toolbar button headlessly, and the alert's showAndWait would block interact()
        Platform.runLater(mergeButton::fire);
        WaitForAsyncUtils.waitForFxEvents();

        DialogPane dialogPane = lookup(".dialog-pane").queryAs(DialogPane.class);
        assertTrue(dialogPane.getHeaderText().startsWith("Cannot merge"), dialogPane.getHeaderText());
        clickOn(dialogPane.lookupButton(ButtonType.OK));
        assertEquals(List.of(ieee14, ieee118), mainModel.getNetworks());
        assertEquals(ieee14Buses, ieee14.getBusBreakerView().getBusStream().toList().size());
    }
}
