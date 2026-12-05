/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.theme;

import atlantafx.base.theme.CupertinoDark;
import atlantafx.base.theme.CupertinoLight;
import atlantafx.base.theme.Dracula;
import atlantafx.base.theme.NordDark;
import atlantafx.base.theme.NordLight;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Theme;
import javafx.application.Application;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

import java.util.prefs.Preferences;

/**
 * The AtlantaFX themes the user can pick from the Theme menu. A theme is the JavaFX user agent stylesheet, so it
 * applies at once to every window, dialog and popup; {@code styles.css} only uses the themes' {@code -color-*}
 * variables, so that it follows a light or dark theme. The choice persists across runs with the Java Preferences
 * API, like the language ({@code LanguagePreferences}).
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public enum AppTheme {
    PRIMER_LIGHT(new PrimerLight()),
    PRIMER_DARK(new PrimerDark()),
    NORD_LIGHT(new NordLight()),
    NORD_DARK(new NordDark()),
    CUPERTINO_LIGHT(new CupertinoLight()),
    CUPERTINO_DARK(new CupertinoDark()),
    DRACULA(new Dracula());

    public static final AppTheme DEFAULT = PRIMER_LIGHT;

    private static final String THEME_KEY = "theme";

    private static final Preferences PREFERENCES = Preferences.userNodeForPackage(AppTheme.class);

    private static final ReadOnlyObjectWrapper<AppTheme> CURRENT = new ReadOnlyObjectWrapper<>();

    private final Theme theme;

    AppTheme(Theme theme) {
        this.theme = theme;
    }

    /** The theme's own name (a proper name, not translated), for the Theme menu. */
    public String displayName() {
        return theme.getName();
    }

    /** The applied theme, null until {@link #applyPersisted()} or {@link #apply()}. */
    public static AppTheme current() {
        return CURRENT.get();
    }

    /** The applied theme, for what the theme doesn't style itself (e.g. the diagrams' WebView pages). */
    public static ReadOnlyObjectProperty<AppTheme> currentProperty() {
        return CURRENT.getReadOnlyProperty();
    }

    public boolean isDark() {
        return theme.isDarkMode();
    }

    /**
     * A color of the applied theme's palette, as CSS ({@code rgba(...)}), by its looked-up name: {@code -color-bg-default}.
     * Resolved by the theme's stylesheet itself, on a region of a scene of its own (its manifest lacks some colors, e.g.
     * the backgrounds); on the FX thread, the theme applied.
     */
    public static String resolveColor(String lookedUpColor) {
        Region region = new Region();
        // not styling: the one way to have JavaFX resolve a looked-up color
        region.setStyle("-fx-background-color: " + lookedUpColor + ";");
        new Scene(region);
        region.applyCss();
        if (region.getBackground() != null && region.getBackground().getFills().getFirst().getFill() instanceof Color color) {
            return "rgba(%d, %d, %d, %s)".formatted(Math.round(color.getRed() * 255), Math.round(color.getGreen() * 255),
                    Math.round(color.getBlue() * 255), color.getOpacity());
        }
        throw new IllegalArgumentException("Not a color of the theme: " + lookedUpColor);
    }

    /** Applies the theme saved by the last {@link #select()}, or the default one. */
    public static void applyPersisted() {
        String name = PREFERENCES.get(THEME_KEY, DEFAULT.name());
        AppTheme persisted = DEFAULT;
        for (AppTheme candidate : values()) {
            if (candidate.name().equals(name)) {
                persisted = candidate;
            }
        }
        persisted.apply();
    }

    /** Applies this theme and saves it as the user's choice. */
    public void select() {
        PREFERENCES.put(THEME_KEY, name());
        apply();
    }

    /** Applies this theme to the whole application, without saving it. */
    public void apply() {
        Application.setUserAgentStylesheet(theme.getUserAgentStylesheet());
        CURRENT.set(this);
    }
}
