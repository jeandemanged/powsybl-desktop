/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.controls;

import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Labeled;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;

import java.util.List;

/**
 * A toolbar whose buttons lose their text, one group after the other, when it gets too narrow: they stay in sight as
 * icons, with their text as tooltip, where a {@link ToolBar} moves its last ones to an overflow menu. That menu remains
 * for a toolbar too narrow even for the icons.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class CollapsingToolBar extends ToolBar {

    private List<List<Labeled>> groups = List.of();

    /**
     * The buttons which may lose their text, each having an icon and no tooltip of its own, the first group to lose it
     * first.
     */
    public void setCollapsibleGroups(List<List<Labeled>> collapsibleGroups) {
        groups = List.copyOf(collapsibleGroups);
        requestLayout();
    }

    // at each layout, as the widths depend on the texts, the language and the theme too
    @Override
    protected void layoutChildren() {
        groups.forEach(group -> show(group, ContentDisplay.LEFT));
        for (List<Labeled> group : groups) {
            // not prefWidth, cached until the next layout request
            if (computePrefWidth(-1) <= getWidth()) {
                break;
            }
            show(group, ContentDisplay.GRAPHIC_ONLY);
        }
        groups.forEach(group -> group.forEach(CollapsingToolBar::updateTooltip));
        super.layoutChildren();
    }

    private static void show(List<Labeled> group, ContentDisplay display) {
        group.forEach(button -> button.setContentDisplay(display));
    }

    private static void updateTooltip(Labeled button) {
        boolean collapsed = button.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY;
        if (collapsed != (button.getTooltip() != null)) {
            button.setTooltip(collapsed ? new Tooltip(button.getText()) : null);
        }
    }
}
