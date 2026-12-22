/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.window;

import com.powsybl.powsybldesktop.utils.OpenTarget;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.web.WebView;

/**
 * Makes what is drawn in a web view (a diagram, the map) links, as {@link Links}: the page only tells what was clicked,
 * {@link #target()} tells where to open it. The page gets no click for the middle button: its {@code clickAt(x, y)}
 * function is called instead, with the pointer in CSS pixels of the viewport, unless the button dragged (panning).
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class WebClicks {

    private OpenTarget target = OpenTarget.CURRENT_TAB;

    public WebClicks(WebView webView) {
        // before the web view passes it to the page, which calls back meanwhile
        webView.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            OpenTarget clicked = Links.targetOf(event);
            target = clicked == null ? OpenTarget.CURRENT_TAB : clicked;
            if (event.getButton() == MouseButton.MIDDLE) {
                if (event.isStillSincePress()) {
                    double zoom = webView.getZoom();
                    webView.getEngine().executeScript("clickAt(" + event.getX() / zoom + ", " + event.getY() / zoom + ")");
                }
                target = OpenTarget.CURRENT_TAB;
            }
        });
        webView.addEventHandler(MouseEvent.MOUSE_RELEASED, _ -> target = OpenTarget.CURRENT_TAB);
    }

    /**
     * Where the click being handled opens a page.
     */
    public OpenTarget target() {
        return target;
    }
}
