/*
    Copyright 2018-2026 Dmitry Isaenko

    This file is part of mplayer4anime.

    mplayer4anime is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    mplayer4anime is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with mplayer4anime.  If not, see <https://www.gnu.org/licenses/>.
 */
package mplayer4anime.ui;

import javafx.scene.Scene;
import mplayer4anime.Theme;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Applies the selected {@link Theme} to a scene. Theme stylesheets are added at scene level, so they style generic
 * controls (menus, labels, dialogs...) while the per-node stylesheets from the FXML files keep their own styling.
 */
public final class Themes {
    private static final Logger log = LoggerFactory.getLogger(Themes.class);

    private Themes() {
    }

    public static void apply(Scene scene, Theme theme) {
        if (scene == null)
            return;
        // Strip every theme first: switching from one theme to another must not stack
        for (var candidate : Theme.values()) {
            var url = stylesheetUrl(candidate);
            if (url != null)
                scene.getStylesheets().remove(url);
        }
        var url = stylesheetUrl(theme);
        if (url != null && !scene.getStylesheets().contains(url))
            scene.getStylesheets().add(url);
    }

    private static String stylesheetUrl(Theme theme) {
        if (theme.getStylesheet() == null)
            return null;
        var resource = Themes.class.getResource(theme.getStylesheet());
        if (resource == null) {
            log.error("Stylesheet for the {} theme is missing", theme);
            return null;
        }
        return resource.toExternalForm();
    }
}
