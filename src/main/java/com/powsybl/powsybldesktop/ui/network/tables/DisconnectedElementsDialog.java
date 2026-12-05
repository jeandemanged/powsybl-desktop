/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.network.tables;

import com.powsybl.powsybldesktop.network.ElementCandidate;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Modal popup listing the elements a contingency disconnected besides its own (the security analysis results'
 * Disconnected Elements column): their id, name and type, by type then id.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class DisconnectedElementsDialog {

    private DisconnectedElementsDialog() {
    }

    static void show(Window owner, String contingencyName, List<ElementCandidate> elements) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setResizable(true);
        dialog.setTitle(Messages.get("securityAnalysisResults.disconnectedElements.title", contingencyName));
        dialog.getDialogPane().setContent(table(elements));
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    static TableView<ElementCandidate> table(List<ElementCandidate> elements) {
        TableView<ElementCandidate> table = new TableView<>();
        table.getColumns().add(column("desktop.common.column.type", ElementCandidate::kind, 200));
        table.getColumns().add(column("desktop.common.column.id", ElementCandidate::id, 180));
        table.getColumns().add(column("desktop.common.column.name", ElementCandidate::name, 180));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getItems().setAll(elements.stream()
                .sorted(Comparator.comparing(ElementCandidate::kind).thenComparing(ElementCandidate::id))
                .toList());
        table.setPrefSize(600, 400);
        return table;
    }

    private static TableColumn<ElementCandidate, String> column(String headerKey, Function<ElementCandidate, String> getter, double width) {
        TableColumn<ElementCandidate, String> column = new TableColumn<>(Messages.get(headerKey));
        column.setPrefWidth(width);
        column.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(getter.apply(cellData.getValue())));
        return column;
    }
}
