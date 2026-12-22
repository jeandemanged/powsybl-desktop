/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.map;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.iidm.network.Substation;
import com.powsybl.iidm.network.extensions.Coordinate;
import com.powsybl.iidm.network.extensions.SubstationPosition;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.map.MapNetworkData;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.testutil.SubnetworksTestFactory;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Await;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class MapControllerContextMenuTest extends AbstractHeadlessApplicationTest {

    // generous: the WebView loads slowly while the suite runs a test JVM per core

    private MapController controller;
    private WebView webView;
    private ListView<MapNetworkData.UnplacedSubstation> unplacedList;
    private TitledPane positionsPane;
    private Network network;
    private MainModel mainModel;
    private SceneModel sceneModel;

    @Override
    @SuppressWarnings("unchecked")
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/map/map-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();
        webView = (WebView) root.lookup(".web-view");
        positionsPane = (TitledPane) root.lookup("#positionsPane");
        // in the titled pane's content, only part of the scene graph once its skin exists
        unplacedList = (ListView<MapNetworkData.UnplacedSubstation>) positionsPane.getContent().lookup("#unplacedListView");

        mainModel = new MainModel();
        sceneModel = new SceneModel(mainModel);
        network = IeeeCdfNetworkFactory.create14();
        mainModel.addNetwork(network);
        sceneModel.setNetwork(network);
        controller.setSceneModel(sceneModel);

        stage.setScene(new Scene(root, 900, 700));
        stage.show();
    }

    @AfterEach
    void tearDown() {
        interact(() -> {
            Window.getWindows().stream().filter(ContextMenu.class::isInstance).toList().forEach(Window::hide);
            controller.dispose();
        });
    }

    // the WebView, its own context menu disabled, doesn't dispatch contextmenu events to the page: MapController
    // handles the JavaFX event and asks map.js where the pointer is
    @Test
    void rightClickOffersANewSubstationHere() throws TimeoutException {
        waitForEngine();

        assertEquals(List.of(Messages.get("edit.menu.newSubstationHere")), rightClick(webView.getWidth() / 2, webView.getHeight() / 2));
    }

    // IEEE 14 has no positions at all: its substations are placed from the list, each click selecting the next one
    @Test
    void placesUnplacedSubstationsOneAfterTheOther() throws TimeoutException {
        waitForEngine();
        int substations = network.getSubstationCount();
        Await.untilOnFx(() -> unplacedList.getItems().size() == substations);
        interact(() -> {
            positionsPane.setExpanded(true);
            unplacedList.getSelectionModel().select(0);
        });
        String first = unplacedList.getItems().getFirst().id();

        interact(() -> controller.onPlace(48, 2));
        Await.untilOnFx(() -> unplacedList.getItems().size() == substations - 1
                && unplacedList.getSelectionModel().getSelectedIndex() == 0);

        assertEquals(new Coordinate(48, 2), network.getSubstation(first).getExtension(SubstationPosition.class).getCoordinate());
        assertNotEquals(first, unplacedList.getSelectionModel().getSelectedItem().id());

        // the view is fitted to the only substation placed, which is then in its middle
        interact(() -> unplacedList.getSelectionModel().clearSelection());
        List<String> items = rightClick(webView.getWidth() / 2, webView.getHeight() / 2);
        assertTrue(items.contains(Messages.get("map.edit.moveSubstation")));
        // its diagram and its voltage levels' come first
        Substation substation = network.getSubstation(first);
        assertEquals(Messages.get("map.contextMenu.singleLineDiagram", substation.getNameOrId()), items.getFirst());
        List<String> links = items.subList(1, items.indexOf(null));
        assertEquals(List.of(Messages.get("browser.link.openInNewTab"), Messages.get("browser.link.openInNewWindow")), links.subList(links.size() - 2, links.size()));
        assertEquals(substation.getVoltageLevelStream().count(), links.size() - 2);
    }

    // none of these substations has a position: the unplaced ones are all of the network shown
    @Test
    void showsTheWholeRootNetworkOfASelectedSubnetwork() throws TimeoutException {
        waitForEngine();
        Network root = SubnetworksTestFactory.create();
        Network subnetwork = root.getSubnetwork(SubnetworksTestFactory.NODE_BREAKER);
        assertTrue(subnetwork.getSubstationCount() < root.getSubstationCount());

        interact(() -> {
            mainModel.addNetwork(root);
            sceneModel.setNetwork(subnetwork);
        });

        Await.untilOnFx(() -> unplacedList.getItems().size() == root.getSubstationCount());
    }

    private void waitForEngine() throws TimeoutException {
        Await.until(() -> WaitForAsyncUtils.asyncFx(() ->
                webView.getEngine().executeScript("typeof window.controller !== 'undefined'")).get().equals(Boolean.TRUE));
    }

    // the texts of the context menu shown at x, y
    private List<String> rightClick(double x, double y) {
        interact(() -> {
            // the event's coordinates are the scene's
            Point2D scene = webView.localToScene(x, y);
            Point2D screen = webView.localToScreen(x, y);
            Event.fireEvent(webView, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, scene.getX(), scene.getY(),
                    screen.getX(), screen.getY(), false, null));
        });
        WaitForAsyncUtils.waitForFxEvents();

        ContextMenu menu = Window.getWindows().stream()
                .filter(window -> window instanceof ContextMenu && window.isShowing())
                .map(ContextMenu.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("No context menu"));
        return menu.getItems().stream().map(MenuItem::getText).toList();
    }
}
