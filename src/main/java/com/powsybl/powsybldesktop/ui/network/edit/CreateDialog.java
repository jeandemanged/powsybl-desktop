/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.edit;

import com.powsybl.commons.PowsyblException;
import com.powsybl.iidm.network.Identifiable;
import com.powsybl.powsybldesktop.parameters.GuiParameters;
import com.powsybl.powsybldesktop.parameters.ParametersModel;
import com.powsybl.powsybldesktop.ui.form.CreationForm;
import com.powsybl.powsybldesktop.ui.form.TableColumnSupport;
import com.powsybl.powsybldesktop.ui.network.detail.EquipmentDetails;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import com.powsybl.powsybldesktop.ui.window.TabDialog;
import com.powsybl.powsybldesktop.utils.Messages;
import com.powsybl.powsybldesktop.utils.OpenTarget;
import javafx.beans.binding.Bindings;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;

import java.util.function.Supplier;

/**
 * The dialog of a {@link CreationForm}: OK applies it, and only closes the dialog once applied - a value that
 * can't be read or a change IIDM refuses is shown on its editor (or on the form), the dialog staying open to fix it.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class CreateDialog {

    private CreateDialog() {
    }

    /**
     * @param apply reads the form and applies it, returning what it created
     */
    public static <T> TabDialog<T> show(SceneModel sceneModel, String title, CreationForm form, Supplier<T> apply) {
        return show(sceneModel, title, form, null, apply);
    }

    /**
     * Same as {@link #show(SceneModel, String, CreationForm, Supplier)}, then opens the created equipment's detail view
     * unless the user unchecked it, to set what the form doesn't ask for. The choice is remembered in the
     * {@link GuiParameters}.
     */
    public static <T extends Identifiable<?>> TabDialog<T> showThenDetails(SceneModel sceneModel, String title, CreationForm form, Supplier<T> apply) {
        ParametersModel parametersModel = sceneModel.getMainModel().getParametersModel();
        CheckBox openDetails = new CheckBox(Messages.get("edit.create.openDetails"));
        openDetails.setSelected(parametersModel.getGuiParameters().isOpenDetailsAfterCreation());
        openDetails.selectedProperty().addListener((_, _, selected) -> {
            parametersModel.getGuiParameters().setOpenDetailsAfterCreation(selected);
            parametersModel.guiParametersChanged();
        });
        return show(sceneModel, title, form, openDetails, apply).onResult(created -> {
            if (openDetails.isSelected()) {
                EquipmentDetails.open(sceneModel, created, OpenTarget.CURRENT_TAB);
            }
        });
    }

    private static <T> TabDialog<T> show(SceneModel sceneModel, String title, CreationForm form, Node footer, Supplier<T> apply) {
        TabDialog<T> dialog = new TabDialog<>(sceneModel, title);
        VBox content = new VBox(12);
        ScrollPane scrollPane = new ScrollPane(form.getNode());
        scrollPane.setFitToWidth(true);
        // scrolled when higher than the tab, e.g. a three-winding transformer's legs
        scrollPane.prefViewportHeightProperty().bind(Bindings.createDoubleBinding(
                () -> form.getNode().prefHeight(-1), form.getNode().layoutBoundsProperty()));
        // a wider editor than its column's preferred width (e.g. a date and time) widens the form's minimum only
        scrollPane.prefViewportWidthProperty().bind(Bindings.createDoubleBinding(
                () -> Math.max(form.getNode().prefWidth(-1), form.getNode().minWidth(-1)), form.getNode().layoutBoundsProperty()));
        scrollPane.getStyleClass().add("edge-to-edge");
        content.getChildren().add(scrollPane);
        if (footer != null) {
            content.getChildren().add(footer);
        }
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.disableProperty().bind(form.validProperty().not().or(sceneModel.networkBusyProperty()));
        Object[] created = {null};
        okButton.addEventFilter(ActionEvent.ACTION, event -> {
            try {
                created[0] = apply.get();
            } catch (CreationForm.FieldException e) {
                TableColumnSupport.notifyEditError(e.getEditor(), e);
                event.consume();
            } catch (PowsyblException e) {
                TableColumnSupport.notifyEditError(form.getNode(), e);
                event.consume();
            } catch (IllegalArgumentException | IllegalStateException e) {
                TableColumnSupport.notifyEditError(form.getNode(), new PowsyblException(e.getMessage(), e));
                event.consume();
            }
        });
        @SuppressWarnings("unchecked")
        Supplier<T> result = () -> (T) created[0];
        dialog.setResultConverter(buttonType -> buttonType == ButtonType.OK ? result.get() : null);
        return dialog.show();
    }
}
