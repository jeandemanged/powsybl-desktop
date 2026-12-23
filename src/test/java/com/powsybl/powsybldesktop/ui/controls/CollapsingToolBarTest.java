/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class CollapsingToolBarTest extends AbstractHeadlessApplicationTest {

    private final Labeled first = new Button("A long first text", new Rectangle(16, 16));
    private final Labeled second = new MenuButton("A long second text", new Rectangle(16, 16));
    private final Labeled third = new Button("A long third text", new Rectangle(16, 16));
    private final CollapsingToolBar toolBar = new CollapsingToolBar();

    @Override
    public void start(Stage stage) {
        toolBar.getItems().addAll(first, second, third);
        toolBar.setCollapsibleGroups(List.of(List.of(second, third), List.of(first)));
        stage.setScene(new Scene(new Pane(toolBar), 900, 100));
        stage.show();
    }

    private void setWidth(double width) {
        interact(() -> {
            toolBar.setMinWidth(width);
            toolBar.setMaxWidth(width);
        });
    }

    private List<Labeled> collapsed() {
        return Stream.of(first, second, third).filter(button -> button.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY).toList();
    }

    @Test
    void groupsLoseTheirTextInTurnAndGetItBack() {
        double[] full = new double[1];
        interact(() -> full[0] = Math.ceil(toolBar.prefWidth(-1)));

        setWidth(full[0]);
        assertEquals(List.of(), collapsed());
        assertNull(second.getTooltip());

        setWidth(full[0] - 5);
        assertEquals(List.of(second, third), collapsed());
        assertEquals("A long second text", second.getTooltip().getText());
        assertNull(first.getTooltip());

        setWidth(200);
        assertEquals(List.of(first, second, third), collapsed());

        setWidth(full[0]);
        assertEquals(List.of(), collapsed());
        assertNull(second.getTooltip());
    }

    @Test
    void aLongerTextCollapsesToo() {
        double[] full = new double[1];
        interact(() -> full[0] = Math.ceil(toolBar.prefWidth(-1)));
        setWidth(full[0]);

        interact(() -> first.setText("A much, much longer first text"));

        assertEquals(List.of(second, third), collapsed());
    }
}
