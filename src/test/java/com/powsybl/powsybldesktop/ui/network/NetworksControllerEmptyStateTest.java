/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network;

import com.powsybl.ieeecdf.converter.IeeeCdfNetworkFactory;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.notification.NotificationStatus;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class NetworksControllerEmptyStateTest extends AbstractHeadlessApplicationTest {

    private NetworksController controller;
    private MainModel mainModel;
    private SceneModel sceneModel;

    @TempDir
    private Path directory;

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/network/networks-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();

        mainModel = new MainModel();
        sceneModel = new SceneModel(mainModel);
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

    private VBox noNetworksPane() {
        return lookup("#noNetworksPane").queryAs(VBox.class);
    }

    private BorderPane networkDetailsPane() {
        return lookup("#networkDetailsPane").queryAs(BorderPane.class);
    }

    private StackPane noNetworkSelectedPane() {
        return (StackPane) lookup("#noNetworkSelectedPane").queryAs(StackPane.class);
    }

    @SuppressWarnings("unchecked")
    private TableView<Pair<String, String>> networkInfoTable() {
        return (TableView<Pair<String, String>>) lookup("#networkInfoTable").queryAs(TableView.class);
    }

    @Test
    void noNetworksPaneIsShownWhenNoNetworkIsLoaded() {
        assertTrue(noNetworksPane().isVisible());
    }

    @Test
    void detailsPaneShowsNoNetworkSelected() {
        assertFalse(networkDetailsPane().isVisible());
        assertTrue(noNetworkSelectedPane().isVisible());
        assertTrue(networkInfoTable().getItems().isEmpty());
    }

    @Test
    void clickingOnEmptyTreeViewDoesNotThrow() {
        clickOn(treeView());
        interact(() -> { });

        assertNull(sceneModel.getNetwork());
    }

    private List<String> recentStudyLinks() {
        return lookup("#recentStudiesBox .hyperlink").queryAllAs(Hyperlink.class).stream().map(Hyperlink::getText).toList();
    }

    @Test
    void recentStudiesAreHiddenWhenThereAreNone() {
        assertFalse(lookup("#recentStudiesBox").query().isVisible());
    }

    @Test
    void recentStudiesAreListedAsLinksMostRecentFirst() {
        interact(() -> {
            mainModel.getRecentStudies().add(directory.resolve("a.psbx"));
            mainModel.getRecentStudies().add(directory.resolve("b.psbx"));
        });

        assertTrue(lookup("#recentStudiesBox").query().isVisible());
        assertEquals(List.of("b.psbx", "a.psbx"), recentStudyLinks());
    }

    @Test
    void clickingAMissingRecentStudyRemovesIt() {
        interact(() -> mainModel.getRecentStudies().add(directory.resolve("missing.psbx")));

        clickOn("missing.psbx");

        assertTrue(mainModel.getRecentStudies().getFiles().isEmpty());
        assertEquals(NotificationStatus.ERROR, mainModel.getNotificationsModel().getNotifications().getLast().status());
        assertFalse(lookup("#recentStudiesBox").query().isVisible());
    }

    @Test
    void noNetworksPaneIsHiddenOnceANetworkIsAdded() {
        interact(() -> mainModel.addNetwork(IeeeCdfNetworkFactory.create14()));

        assertFalse(noNetworksPane().isVisible());
    }

    @Test
    void firstNetworkAddedIsAutomaticallySelected() {
        Network ieee14 = IeeeCdfNetworkFactory.create14();
        interact(() -> mainModel.addNetwork(ieee14));

        assertEquals(ieee14, sceneModel.getNetwork());
        assertTrue(networkDetailsPane().isVisible());
        assertFalse(noNetworkSelectedPane().isVisible());
    }

    @Test
    void secondNetworkAddedIsNotAutomaticallySelected() {
        Network ieee14 = IeeeCdfNetworkFactory.create14();
        Network ieee118 = IeeeCdfNetworkFactory.create118();
        interact(() -> mainModel.addNetwork(ieee14));
        interact(() -> mainModel.addNetwork(ieee118));

        assertEquals(ieee14, sceneModel.getNetwork());
    }
}
