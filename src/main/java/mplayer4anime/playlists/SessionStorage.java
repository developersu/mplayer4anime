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
package mplayer4anime.playlists;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * An automatic snapshot of the current session: the three pane lists, the
 * selected entry in each of them, and the location of the saved playlist
 * the session came from (if any).
 * <p>
 * Stored in the application preferences (like every other piece of app state),
 * written on every session change, so the next start reopens what the user was
 * working with even when the playlist was never explicitly saved as a .alpr
 * file. Pane lists are kept as indexed keys (SESSION_V_0, SESSION_V_1, ...)
 * terminated by the first blank entry - the same pattern as RECENT_PLS_i -
 * which avoids the per-value size limit of the preferences store.
 * <p>
 * Playback positions are NOT stored here: they are kept per file in
 * {@link mplayer4anime.AppPreferences} (latest_played_video), which lets
 * every file resume from its own spot.
 */
public class SessionStorage {
    private static final Logger log = LoggerFactory.getLogger(SessionStorage.class);

    // Same node as AppPreferences: the session is just another piece of app state
    private static final Preferences preferences = Preferences.userRoot().node("mplayer4anime");

    // Present and current only when a session snapshot exists
    private static final String SESSION_VER = "SESSION_VER";
    private static final String SESSION_LOC = "SESSION_LOC";
    private static final String SESSION_SUBENC = "SESSION_SUBENC";
    private static final String SESSION_VSEL = "SESSION_VSEL";
    private static final String SESSION_ASEL = "SESSION_ASEL";
    private static final String SESSION_SSEL = "SESSION_SSEL";
    private static final String VIDEO_PREFIX = "SESSION_V_";
    private static final String AUDIO_PREFIX = "SESSION_A_";
    private static final String SUBS_PREFIX = "SESSION_S_";

    private static final String VERSION = "1";

    private final String playlistLocation;
    private final String[] video;
    private final String[] audio;
    private final String[] subtitles;
    private final String subEncoding;
    private final int videoSelection;
    private final int audioSelection;
    private final int subsSelection;

    public SessionStorage(String[] video,
                          String[] audio,
                          String[] subs,
                          String subEncoding,
                          String playlistLocation,
                          int videoSelection,
                          int audioSelection,
                          int subsSelection) {
        this.video = video;
        this.audio = audio;
        this.subtitles = subs;
        this.subEncoding = subEncoding;
        this.playlistLocation = playlistLocation;
        this.videoSelection = videoSelection;
        this.audioSelection = audioSelection;
        this.subsSelection = subsSelection;
    }

    public String getPlaylistLocation() {
        return playlistLocation;
    }

    public String[] getVideo() {
        return video;
    }

    public String[] getAudio() {
        return audio;
    }

    public String[] getSubs() {
        return subtitles;
    }

    public String getSubEncoding() {
        return subEncoding;
    }

    public int getVideoSelection() {
        return videoSelection;
    }

    public int getAudioSelection() {
        return audioSelection;
    }

    public int getSubsSelection() {
        return subsSelection;
    }

    /**
     * Write this snapshot to the application preferences.
     *
     * @return true on success; failures are logged, never thrown: losing the
     * session snapshot must never break the application
     */
    public boolean save() {
        try {
            putList(VIDEO_PREFIX, video);
            putList(AUDIO_PREFIX, audio);
            putList(SUBS_PREFIX, subtitles);
            preferences.put(SESSION_LOC, playlistLocation == null ? "" : playlistLocation);
            preferences.put(SESSION_SUBENC, subEncoding == null ? "" : subEncoding);
            preferences.putInt(SESSION_VSEL, videoSelection);
            preferences.putInt(SESSION_ASEL, audioSelection);
            preferences.putInt(SESSION_SSEL, subsSelection);
            // Written last: marks the snapshot as complete
            preferences.put(SESSION_VER, VERSION);
            // Flush synchronously: this is what keeps the session across crashes and kills
            preferences.flush();
            return true;
        }
        catch (BackingStoreException e) {
            log.warn("Unable to save the session snapshot", e);
        }
        return false;
    }

    /**
     * @return the previously saved session snapshot, or null when there is
     * none (first start) or it is incomplete/of an unknown version
     */
    public static SessionStorage load() {
        if (!VERSION.equals(preferences.get(SESSION_VER, "")))
            return null;
        return new SessionStorage(
                readList(VIDEO_PREFIX),
                readList(AUDIO_PREFIX),
                readList(SUBS_PREFIX),
                preferences.get(SESSION_SUBENC, ""),
                preferences.get(SESSION_LOC, ""),
                preferences.getInt(SESSION_VSEL, -1),
                preferences.getInt(SESSION_ASEL, -1),
                preferences.getInt(SESSION_SSEL, -1));
    }

    // Store a pane list as indexed keys and erase the leftovers of a previously longer one
    private static void putList(String prefix, String[] list) {
        int i = 0;
        if (list != null)
            for (; i < list.length; i++)
                preferences.put(prefix + i, list[i] == null ? "" : list[i]);
        while (preferences.get(prefix + i, null) != null) {
            preferences.remove(prefix + i);
            i++;
        }
    }

    // Read indexed keys until the first missing or blank entry
    private static String[] readList(String prefix) {
        var list = new ArrayList<String>();
        for (int i = 0; ; i++) {
            var entry = preferences.get(prefix + i, "");
            if (entry.isEmpty())
                break;
            list.add(entry);
        }
        return list.toArray(new String[0]);
    }
}
