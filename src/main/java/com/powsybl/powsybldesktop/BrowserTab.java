/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import atlantafx.base.controls.Tab;
import com.powsybl.iidm.network.Network;
import com.powsybl.powsybldesktop.navigation.Route;
import com.powsybl.powsybldesktop.ui.AbstractDisposableController;
import com.powsybl.powsybldesktop.ui.window.DialogLayer;
import com.powsybl.powsybldesktop.ui.window.SceneModel;
import javafx.collections.ListChangeListener;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

import java.util.function.Consumer;

/**
 * A tab: its model, and the view of the page its history is at. The view is only loaded once the tab is selected, and
 * then follows the history.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
final class BrowserTab extends AbstractDisposableController {

    private final SceneModel sceneModel;
    private final Tab header = new Tab();
    private final DialogLayer content;
    private Pages.LoadedPage page;
    private boolean selected;
    // navigated to while not selected
    private Route toShow;

    /**
     * @param onNetwork     called with each network the tab shows
     * @param onRouteChange called when its title may change, see {@link #updateTitle}
     */
    BrowserTab(SceneModel sceneModel, Consumer<Network> onNetwork, Runnable onRouteChange) {
        this.sceneModel = sceneModel;
        this.content = new DialogLayer(sceneModel);
        listenerManager.listen(sceneModel.networkProperty(), (_, _, network) -> onNetwork.accept(network));
        onNetwork.accept(sceneModel.getNetwork());
        header.setUserData(this);
        header.setTooltip(new Tooltip());
        // null: a transient value before each navigation, see NavigationHistory
        listenerManager.listen(sceneModel.getHistory().currentRouteProperty(), (_, _, route) -> {
            if (route != null) {
                navigated(route);
            }
        });
        // not the current route: a view records and replaces entries without navigating
        listenerManager.listen(sceneModel.getHistory().getPast(), (ListChangeListener<Route>) _ -> onRouteChange.run());
    }

    SceneModel sceneModel() {
        return sceneModel;
    }

    Tab header() {
        return header;
    }

    StackPane content() {
        return content;
    }

    /** The loaded page, null if the tab was never selected. */
    Pages.LoadedPage page() {
        return page;
    }

    private void navigated(Route route) {
        sceneModel.dismissDialogs();
        sceneModel.selectNetworkOf(route);
        toShow = route;
        if (selected) {
            showPending();
        }
    }

    void setSelected(boolean selected) {
        this.selected = selected;
        if (selected) {
            showPending();
        }
    }

    private void showPending() {
        Route route = toShow;
        if (route == null) {
            return;
        }
        toShow = null;
        if (page == null || !page.canShow(sceneModel.routes(), route)) {
            disposePage();
            page = Pages.load(route, sceneModel);
            content.setPage(page.view().root());
        }
        page.show().accept(route);
    }

    /**
     * Loads the view again, e.g. in another language.
     */
    void reload() {
        sceneModel.dismissDialogs();
        if (page != null) {
            disposePage();
            toShow = sceneModel.getHistory().getCurrent();
            if (selected) {
                showPending();
            }
        }
    }

    /** The network of the page shown, null if it shows none. */
    Network shownNetwork() {
        Route current = sceneModel.getHistory().getCurrent();
        return current == null ? null : sceneModel.routes().networkOf(current);
    }

    void updateTitle(boolean withNetwork) {
        Route current = sceneModel.getHistory().getCurrent();
        header.setText(current == null ? "" : sceneModel.routes().title(current, withNetwork));
        header.getTooltip().setText(current == null ? "" : sceneModel.routes().describe(current));
    }

    private void disposePage() {
        if (page != null) {
            page.view().controller().dispose();
            content.setPage(null);
            page = null;
        }
    }

    @Override
    public void dispose() {
        super.dispose();
        sceneModel.dismissDialogs();
        disposePage();
        sceneModel.dispose();
    }
}
