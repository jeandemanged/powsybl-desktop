/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.iidm.network.Substation;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.SceneView;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.util.Objects;

/**
 * The page of a substation's geographical tags, with a field to add new ones. PowSyBl's
 * {@link Substation#addGeographicalTag(String)} has no matching remove method and {@link Substation#getGeographicalTags()}
 * returns an unmodifiable set, so tags can only be added here, not removed.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class GeographicalTagsController extends AbstractDisposableController implements SceneView {

    @FXML
    Label titleLabel;
    @FXML
    ListView<String> tagsListView;
    @FXML
    TextField newTagField;
    @FXML
    Button addButton;

    private SceneModel sceneModel;
    private Substation substation;

    @Override
    public void setSceneModel(SceneModel sceneModel) {
        this.sceneModel = Objects.requireNonNull(sceneModel);
        newTagField.disableProperty().bind(sceneModel.networkBusyProperty());
        addButton.disableProperty().bind(sceneModel.networkBusyProperty());
        // e.g. added in another tab
        listenerManager.listen(sceneModel.getMainModel().updateProperty(), (_, _, _) -> refresh());
    }

    public void show(Substation substation) {
        this.substation = substation;
        refresh();
    }

    private void refresh() {
        if (substation != null && sceneModel.getMainModel().getNetworks().contains(substation.getNetwork())) {
            titleLabel.setText(Messages.get("substations.geographicalTags.title", substation.getNameOrId()));
            tagsListView.getItems().setAll(substation.getGeographicalTags());
        }
    }

    @FXML
    void onAdd() {
        String tag = newTagField.getText().trim();
        if (!tag.isEmpty() && substation != null) {
            substation.addGeographicalTag(tag);
            newTagField.clear();
            sceneModel.getMainModel().setUpdate();
        }
    }
}
