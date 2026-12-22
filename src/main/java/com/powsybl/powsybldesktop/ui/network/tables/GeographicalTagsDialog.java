/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.iidm.network.Substation;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * A substation's geographical tags, with a field to add new ones, each applied at once. PowSyBl's
 * {@link Substation#addGeographicalTag(String)} has no matching remove method and {@link Substation#getGeographicalTags()}
 * returns an unmodifiable set, so tags can only be added here, not removed.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class GeographicalTagsDialog {

    private GeographicalTagsDialog() {
    }

    static void show(SceneModel sceneModel, Substation substation) {
        ListView<String> tags = new ListView<>();
        tags.setId("geographicalTags");
        tags.setPrefSize(360, 220);
        // the field gets the focus, to type at once
        tags.setFocusTraversable(false);
        tags.getItems().setAll(substation.getGeographicalTags());

        TextField newTag = new TextField();
        newTag.setId("newGeographicalTag");
        newTag.setPromptText(Messages.get("substations.geographicalTags.newTagPrompt"));
        newTag.disableProperty().bind(sceneModel.networkBusyProperty());
        HBox.setHgrow(newTag, Priority.ALWAYS);
        Button add = new Button(Messages.get("desktop.common.action.add"));
        add.disableProperty().bind(sceneModel.networkBusyProperty());
        EventHandler<ActionEvent> onAdd = _ -> {
            String tag = newTag.getText().trim();
            if (!tag.isEmpty()) {
                substation.addGeographicalTag(tag);
                tags.getItems().setAll(substation.getGeographicalTags());
                newTag.clear();
                sceneModel.getMainModel().setUpdate();
            }
        };
        newTag.setOnAction(onAdd);
        add.setOnAction(onAdd);

        VBox content = new VBox(8, tags, new HBox(5, newTag, add));
        content.setPadding(new Insets(10));
        VBox.setVgrow(tags, Priority.ALWAYS);
        TabDialog<Void> dialog = new TabDialog<>(sceneModel, Messages.get("substations.geographicalTags.title", substation.getNameOrId()));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        dialog.show();
    }
}
