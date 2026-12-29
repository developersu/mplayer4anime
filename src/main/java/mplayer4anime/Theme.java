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
package mplayer4anime;

/**
 * UI themes. A theme is a stylesheet layered over the application on top of the scene;
 * {@link Theme#DEFAULT} means "no extra stylesheet", just JavaFX defaults plus the per-node ones.
 */
public enum Theme {
    DEFAULT(null),
    DARK("/res/theme_dark.css");

    private final String stylesheet;

    Theme(String stylesheet) {
        this.stylesheet = stylesheet;
    }

    public String getStylesheet() {
        return stylesheet;
    }

    @Override
    public String toString() {
        return name().toLowerCase();
    }
}
