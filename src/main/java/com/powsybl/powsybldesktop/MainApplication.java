/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop;

import com.powsybl.powsybldesktop.core.MainModel;
import com.powsybl.powsybldesktop.core.RecentStudies;
import com.powsybl.powsybldesktop.notification.Notification;
import com.powsybl.powsybldesktop.parameters.ParametersConfigFile;
import com.powsybl.powsybldesktop.ui.theme.AppTheme;
import com.powsybl.powsybldesktop.utils.LanguagePreferences;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public class MainApplication extends Application {
    private static final Logger LOGGER = LoggerFactory.getLogger(MainApplication.class);
    private static final Duration MIN_SPLASH_DURATION = Duration.seconds(1);

    static {
        // Default JDK JAXP entity-size limits can reject legitimately large CGMES/IIDM network files; 0 disables them.
        System.setProperty("jdk.xml.maxGeneralEntitySizeLimit", "0");
        System.setProperty("jdk.xml.totalEntitySizeLimit", "0");
    }

    @Override
    public void start(Stage stage) {
        LanguagePreferences.applyPersisted();
        AppTheme.applyPersisted();
        MainModel mainModel = new MainModel(RecentStudies.persisted());
        Optional<Notification> parametersLoadError = ParametersConfigFile.load(mainModel.getParametersModel(), ParametersConfigFile.defaultPath());
        // only once the main view listens to notifications, for the error to pop up
        stage.setOnShown(_ -> parametersLoadError.ifPresent(mainModel.getNotificationsModel()::add));

        SplashScreen splash = new SplashScreen();
        splash.show();
        long splashShownAt = System.currentTimeMillis();

        // Loaded on the FX thread, since loading views builds controls; the short pause lets the splash screen be painted
        // first, as this blocks the FX thread while loading.
        PauseTransition splashPainted = new PauseTransition(Duration.millis(50));
        splashPainted.setOnFinished(_ -> {
            Browser browser = new Browser(mainModel);
            Runnable showBrowser = () -> {
                browser.start(stage);
                splash.close();
            };
            Duration elapsed = Duration.millis(System.currentTimeMillis() - splashShownAt);
            Duration remaining = MIN_SPLASH_DURATION.subtract(elapsed);
            if (remaining.greaterThan(Duration.ZERO)) {
                PauseTransition delay = new PauseTransition(remaining);
                delay.setOnFinished(_ -> showBrowser.run());
                delay.play();
            } else {
                showBrowser.run();
            }
        });
        splashPainted.play();
    }
}
