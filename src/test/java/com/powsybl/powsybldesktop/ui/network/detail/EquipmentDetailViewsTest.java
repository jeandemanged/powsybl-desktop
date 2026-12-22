/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.detail;

import com.powsybl.iidm.network.Area;
import com.powsybl.iidm.network.Container;
import com.powsybl.iidm.network.Country;
import com.powsybl.iidm.network.Generator;
import com.powsybl.iidm.network.Ground;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.iidm.network.LimitType;
import com.powsybl.iidm.network.Line;
import com.powsybl.iidm.network.LoadingLimits;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.OperationalLimitsGroup;
import com.powsybl.iidm.network.OverloadManagementSystem;
import com.powsybl.iidm.network.PhaseTapChanger;
import com.powsybl.iidm.network.ShuntCompensator;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.Switch;
import com.powsybl.iidm.network.TapChanger;
import com.powsybl.iidm.network.ThreeSides;
import com.powsybl.iidm.network.TopologyKind;
import com.powsybl.iidm.network.TwoSides;
import com.powsybl.iidm.network.TwoWindingsTransformer;
import com.powsybl.iidm.network.test.BatteryNetworkFactory;
import com.powsybl.iidm.network.test.BoundaryLineNetworkFactory;
import com.powsybl.iidm.network.test.EurostagTutorialExample1Factory;
import com.powsybl.iidm.network.test.FourSubstationsNodeBreakerFactory;
import com.powsybl.iidm.network.test.ThreeWindingsTransformerNetworkFactory;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.search.NetworkSearch;
import com.powsybl.powsybldesktop.search.NetworkSearchIndex;
import com.powsybl.powsybldesktop.ui.network.limits.OperationalLimitsPane;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.LoadedView;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Labels;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every equipment type's detail view, and the limits, tap changer and shunt sections editors.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class EquipmentDetailViewsTest extends AbstractHeadlessApplicationTest {

    private final StackPane host = new StackPane();
    private final List<LoadedView> views = new ArrayList<>();
    private MainModel mainModel;
    private SceneModel sceneModel;

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(host, 1000, 700));
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(() -> views.forEach(view -> view.controller().dispose()));
    }

    private AbstractEquipmentDetailController<?> open(Network network, Identifiable<?> equipment) {
        LoadedView[] view = new LoadedView[1];
        interact(() -> {
            mainModel = new MainModel();
            sceneModel = new SceneModel(mainModel);
            mainModel.addNetwork(network);
            sceneModel.setNetwork(network);
            view[0] = EquipmentDetails.load(equipment, sceneModel);
            host.getChildren().setAll(view[0].root());
        });
        views.add(view[0]);
        return (AbstractEquipmentDetailController<?>) view[0].controller();
    }

    private static <T extends Node> T content(AbstractEquipmentDetailController<?> controller, String tabKey, Class<T> type) {
        Node content = controller.tabPane.getTabs().stream()
                .filter(tab -> tab.getText().equals(Messages.get(tabKey)))
                .map(Tab::getContent)
                .findFirst().orElseThrow();
        return type.cast(content instanceof ScrollPane scrollPane ? scrollPane.getContent() : content);
    }

    private static <T extends ButtonBase> T button(Node root, Class<T> type, String text) {
        return root.lookupAll("*").stream()
                .filter(type::isInstance)
                .map(type::cast)
                .filter(button -> text.equals(button.getText()))
                .findFirst().orElseThrow(() -> new AssertionError("No button " + text));
    }

    @Test
    void everyEquipmentTypeHasADetailView() {
        Network fourSubstations = FourSubstationsNodeBreakerFactory.create();
        Network eurostag = EurostagTutorialExample1Factory.createWithTieLine();
        Network threeWindings = ThreeWindingsTransformerNetworkFactory.create();
        Network battery = BatteryNetworkFactory.create();
        Network boundaryLine = BoundaryLineNetworkFactory.create();
        List<Identifiable<?>> equipments = new ArrayList<>();
        Stream.of(fourSubstations.getGeneratorStream(), fourSubstations.getLoadStream(), fourSubstations.getShuntCompensatorStream(),
                        fourSubstations.getStaticVarCompensatorStream(), fourSubstations.getVscConverterStationStream(),
                        fourSubstations.getLccConverterStationStream(), fourSubstations.getHvdcLineStream(), fourSubstations.getLineStream(),
                        fourSubstations.getTwoWindingsTransformerStream(), fourSubstations.getBusbarSectionStream(), fourSubstations.getSwitchStream(),
                        fourSubstations.getSubstationStream(), fourSubstations.getVoltageLevelStream(),
                        eurostag.getTieLineStream(), threeWindings.getThreeWindingsTransformerStream(), battery.getBatteryStream(),
                        boundaryLine.getBoundaryLineStream())
                .forEach(stream -> equipments.add(stream.findFirst().orElseThrow()));
        for (Identifiable<?> equipment : equipments) {
            assertTrue(EquipmentDetails.supports(equipment), equipment.getId());
            AbstractEquipmentDetailController<?> controller = open(equipment.getNetwork(), equipment);
            interact(() -> mainModel.setUpdate());
            assertTrue(controller.titleLabel.getText().contains(equipment.getNameOrId()), equipment.getId());
            // main, extensions and properties tabs at least
            assertTrue(controller.tabPane.getTabs().size() >= 3, equipment.getId());
            assertFalse(controller.linksBox.getChildren().size() < 2, equipment.getId());
            assertEquals(!(equipment instanceof Switch || equipment instanceof Container<?>), host.lookup(".equipment-symbol") != null, equipment.getId());
        }
    }

    @Test
    void groundAreaAndOverloadManagementSystemHaveADetailView() {
        Network network = EurostagTutorialExample1Factory.createWithTieLinesAndAreas();
        Ground ground = network.getVoltageLevel("VLLOAD").newGround().setId("GROUND").setBus("NLOAD").add();
        OverloadManagementSystem system = network.getSubstation("P2").newOverloadManagementSystem().setId("OMS").setEnabled(true)
                .setMonitoredElementId("NHV2_NLOAD").setMonitoredElementSide(ThreeSides.ONE)
                .newBranchTripping().setKey("T1").setBranchToOperateId("NHV2_NLOAD").setSideToOperate(TwoSides.TWO).setCurrentLimit(1000).setOpenAction(true).add()
                .add();
        Area area = network.getAreaStream().findFirst().orElseThrow();
        for (Identifiable<?> equipment : List.<Identifiable<?>>of(ground, area, system)) {
            AbstractEquipmentDetailController<?> controller = open(network, equipment);
            interact(() -> mainModel.setUpdate());
            assertTrue(controller.titleLabel.getText().contains(equipment.getNameOrId()), equipment.getId());
            assertTrue(controller.tabPane.getTabs().size() >= 3, equipment.getId());
        }

        AbstractEquipmentDetailController<?> controller = open(network, area);
        long voltageLevels = area.getVoltageLevelStream().count();
        VBox pane = content(controller, "desktop.common.equipment.voltageLevel.plural", VBox.class);
        interact(() -> {
            ComboBox<?> candidates = (ComboBox<?>) pane.lookup(".combo-box");
            candidates.getSelectionModel().selectFirst();
            button(pane, Button.class, Messages.get("desktop.common.action.add")).fire();
        });
        assertEquals(voltageLevels + 1, area.getVoltageLevelStream().count());
    }

    @Test
    void movesNodeInNodeBreakerTopology() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        Generator generator = network.getGenerator("GH1");
        TextField node = formField(open(network, generator), "detail.node", TextField.class);
        interact(() -> {
            node.setText("99");
            node.getOnAction().handle(null);
        });
        assertEquals(99, generator.getTerminal().getNodeBreakerView().getNode());
        assertEquals("99", node.getText());
    }

    @Test
    void showsSwitchNodes() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        Switch sw = network.getSwitchStream().findFirst().orElseThrow();
        AbstractEquipmentDetailController<?> controller = open(network, sw);
        assertEquals(String.valueOf(sw.getVoltageLevel().getNodeBreakerView().getNode1(sw.getId())),
                formField(controller, "detail.switch.node1", Labeled.class).getText());
        assertEquals(String.valueOf(sw.getVoltageLevel().getNodeBreakerView().getNode2(sw.getId())),
                formField(controller, "detail.switch.node2", Labeled.class).getText());
    }

    @Test
    void substationListsVoltageLevelsCreatedAndRemovedElsewhere() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        Substation substation = network.getSubstation("S1");
        VBox links = formField(open(network, substation), "desktop.common.equipment.voltageLevel.plural", VBox.class);
        int shown = links.getChildren().size();

        interact(() -> {
            substation.newVoltageLevel().setId("NEW_VL").setNominalV(20).setTopologyKind(TopologyKind.BUS_BREAKER).add();
            mainModel.setUpdate();
        });
        assertEquals(shown + 1, links.getChildren().size());
        assertEquals("NEW_VL", ((Hyperlink) links.getChildren().getLast()).getText());

        interact(() -> {
            network.getVoltageLevel("NEW_VL").remove();
            mainModel.setUpdate();
        });
        assertEquals(shown, links.getChildren().size());
    }

    /**
     * The editor in the main form's row of {@code labelKey}.
     */
    private static <T extends Node> T formField(AbstractEquipmentDetailController<?> controller, String labelKey, Class<T> type) {
        GridPane form = (GridPane) controller.form.getNode();
        String label = Messages.get(labelKey);
        Node labelNode = form.getChildren().stream()
                .filter(node -> node instanceof Labeled labeled && label.equals(labeled.getText()))
                .findFirst().orElseThrow();
        return type.cast(form.getChildren().stream()
                .filter(node -> GridPane.getColumnIndex(node) == 1 && GridPane.getRowIndex(node).equals(GridPane.getRowIndex(labelNode)))
                .findFirst().orElseThrow());
    }

    @Test
    void generalSectionShowsEquivalentCountriesSubnetworksAndSubstationLinks() {
        Network network = Network.merge(EurostagTutorialExample1Factory.create(), FourSubstationsNodeBreakerFactory.create());
        Line line = network.getLine("NHV1_NHV2_1");
        network.getSubstation("P2").setCountry(Country.BE);
        AbstractEquipmentDetailController<?> controller = open(network, line);

        assertEquals("FR, BE", formField(controller, "desktop.common.column.country", Labeled.class).getText());
        assertEquals(Labels.networkLabel(line.getParentNetwork()), formField(controller, "desktop.common.equipment.subnetwork", Labeled.class).getText());
        assertEquals(List.of("P1", "VLHV1", "P2", "VLHV2"), controller.linksBox.getChildren().stream()
                .filter(Hyperlink.class::isInstance).map(node -> ((Hyperlink) node).getText()).toList());

        CheckBox equivalent = formField(controller, "detail.equivalent", CheckBox.class);
        interact(equivalent::fire);
        assertTrue(line.isEquivalent());
    }

    @Test
    void idAndNameEditsUpdateTheSearchIndex() {
        Network network = EurostagTutorialExample1Factory.create();
        Generator generator = network.getGenerator("GEN");
        open(network, generator);
        NetworkSearchIndex index = NetworkSearchIndex.build(network);
        interact(() -> mainModel.getStudy(network).setSearchIndex(network, index));
        // the general section's id field, followed by the name field
        List<TextField> fields = host.lookupAll(".text-field").stream().map(TextField.class::cast).toList();
        int idField = fields.indexOf(fields.stream().filter(field -> "GEN".equals(field.getText())).findFirst().orElseThrow());

        interact(() -> {
            fields.get(idField).setText("RENAMED_GEN");
            fields.get(idField).fireEvent(new ActionEvent());
            fields.get(idField + 1).setText("Main unit");
            fields.get(idField + 1).fireEvent(new ActionEvent());
        });

        Set<NetworkSearch.Kind> generators = EnumSet.of(NetworkSearch.Kind.GENERATOR);
        assertEquals("RENAMED_GEN", generator.getId());
        assertEquals(List.of(generator), index.search("RENAMED_GEN", generators).matches());
        assertEquals(List.of(generator), index.search("Main unit", generators).matches());
    }

    @Test
    void editsLineLimits() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        Line line = network.getLineStream().findFirst().orElseThrow();
        AbstractEquipmentDetailController<?> controller = open(network, line);
        OperationalLimitsPane pane = content(controller, "detail.tab.limits", OperationalLimitsPane.class);

        TextField groupId = (TextField) pane.lookupAll(".text-field").iterator().next();
        interact(() -> {
            groupId.setText("summer");
            button(pane, Button.class, Messages.get("limits.edit.addGroup")).fire();
        });
        OperationalLimitsGroup group = line.getOperationalLimitsGroup1("summer").orElseThrow();

        MenuButton addLimits = button(pane, MenuButton.class, Messages.get("limits.edit.addLimits"));
        interact(() -> addLimits.getItems().stream()
                .filter(item -> item.getText().equals(Messages.get("desktop.common.limitViolationType.CURRENT")))
                .findFirst().orElseThrow().fire());
        assertTrue(group.getCurrentLimits().isPresent());

        // IIDM refuses temporary limits without permanent limit
        interact(() -> button(pane, Button.class, Messages.get("limits.edit.addTemporaryLimit")).fire());
        assertTrue(group.getLoadingLimits(LimitType.CURRENT).orElseThrow().getTemporaryLimits().isEmpty());

        interact(() -> {
            group.getLoadingLimits(LimitType.CURRENT).orElseThrow().setPermanentLimit(500);
            mainModel.setUpdate();
        });
        interact(() -> button(pane, Button.class, Messages.get("limits.edit.addTemporaryLimit")).fire());
        LoadingLimits limits = group.getLoadingLimits(LimitType.CURRENT).orElseThrow();
        assertEquals(500, limits.getPermanentLimit());
        assertEquals(1, limits.getTemporaryLimits().size());
        assertEquals(1200, limits.getTemporaryLimits().iterator().next().getAcceptableDuration());
        @SuppressWarnings("unchecked")
        TableView<Object> table = (TableView<Object>) pane.lookup(".table-view");
        assertEquals(2, table.getItems().size());

        // the selection checkbox
        interact(() -> pane.lookupAll(".check-box").stream()
                .filter(node -> Messages.get("limits.edit.selected").equals(((Labeled) node).getText()))
                .map(ButtonBase.class::cast)
                .reduce((_, second) -> second).orElseThrow().fire());
        assertTrue(line.getAllSelectedOperationalLimitsGroupIds(TwoSides.ONE).contains("summer"));

        interact(() -> pane.lookupAll(".button").stream()
                .map(ButtonBase.class::cast)
                .filter(button -> Messages.get("limits.edit.removeLimits").equals(button.getText()))
                .reduce((_, second) -> second).orElseThrow().fire());
        assertTrue(line.getOperationalLimitsGroup1("summer").orElseThrow().getCurrentLimits().isEmpty());
    }

    @Test
    void editsTapChangers() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        TwoWindingsTransformer transformer = network.getTwoWindingsTransformerStream()
                .filter(TwoWindingsTransformer::hasPhaseTapChanger)
                .findFirst().orElseThrow();
        transformer.getOptionalRatioTapChanger().ifPresent(TapChanger::remove);
        AbstractEquipmentDetailController<?> controller = open(network, transformer);
        int steps = transformer.getPhaseTapChanger().getStepCount();
        TapChangerPane phasePane = content(controller, "transformers.column.phaseTapChanger", TapChangerPane.class);
        interact(() -> button(phasePane, Button.class, Messages.get("detail.tapChanger.addStep")).fire());
        assertEquals(steps + 1, transformer.getPhaseTapChanger().getStepCount());

        TapChangerPane ratioPane = content(controller, "transformers.column.ratioTapChanger", TapChangerPane.class);
        interact(() -> button(ratioPane, Button.class, Messages.get("desktop.common.action.add")).fire());
        assertNotNull(transformer.getRatioTapChanger());
        assertEquals(1, transformer.getRatioTapChanger().getStepCount());

        interact(() -> button(ratioPane, Button.class, Messages.get("desktop.common.action.remove")).fire());
        assertNull(transformer.getRatioTapChanger());
    }

    @Test
    void phaseTapChangerDiagramShowsEveryStepAndTheCurrentOne() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        TwoWindingsTransformer transformer = network.getTwoWindingsTransformerStream()
                .filter(TwoWindingsTransformer::hasPhaseTapChanger)
                .findFirst().orElseThrow();
        PhaseTapChanger changer = transformer.getPhaseTapChanger();
        AbstractEquipmentDetailController<?> controller = open(network, transformer);
        Parent pane = content(controller, "transformers.column.phaseTapChanger", Parent.class);

        assertEquals(changer.getStepCount() - 1, pane.lookupAll(".phase-diagram-step").size());
        assertEquals(1, pane.lookupAll(".phase-diagram-current").size());
        assertEquals(String.valueOf(changer.getTapPosition()), ((Text) pane.lookup(".phase-diagram-current-label")).getText());

        int other = changer.getTapPosition() == changer.getLowTapPosition() ? changer.getHighTapPosition() : changer.getLowTapPosition();
        interact(() -> {
            changer.setTapPosition(other);
            mainModel.setUpdate();
        });
        interact(() -> pane.applyCss());
        interact(() -> ((Region) pane.lookup(".phase-tap-changer-diagram")).layout());
        assertEquals(String.valueOf(other), ((Text) pane.lookup(".phase-diagram-current-label")).getText());
    }

    @Test
    void showsShuntSections() {
        Network network = FourSubstationsNodeBreakerFactory.create();
        ShuntCompensator shunt = network.getShuntCompensatorStream().findFirst().orElseThrow();
        AbstractEquipmentDetailController<?> controller = open(network, shunt);
        TableView<?> sections = (TableView<?>) content(controller, "detail.section.sections", Parent.class).lookup(".table-view");
        assertEquals(shunt.getMaximumSectionCount(), sections.getItems().size());
        TableColumn<?, ?> qColumn = sections.getColumns().get(3);
        assertEquals(-shunt.getB(1) * Math.pow(shunt.getTerminal().getVoltageLevel().getNominalV(), 2), (Double) qColumn.getCellData(0), 1e-9);
    }
}
