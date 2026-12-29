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
package mplayer4anime.ui.landing;

import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import mplayer4anime.AppPreferences;
import mplayer4anime.media.MediaCollectionFinder;
import mplayer4anime.player.PlayerService;
import mplayer4anime.playlists.JsonStorage;
import mplayer4anime.playlists.Playlists;
import mplayer4anime.playlists.SessionStorage;
import mplayer4anime.ui.CollectionSelectionDialog;
import mplayer4anime.ui.ServiceWindow;
import mplayer4anime.ui.Themes;
import mplayer4anime.ui.about.AboutWindow;
import mplayer4anime.ui.landing.panes.ControllerPane;
import mplayer4anime.ui.landing.panes.ControllerPaneSubtitles;
import mplayer4anime.ui.landing.panes.PaneType;
import mplayer4anime.ui.settings.SettingsWindow;

import java.io.File;
import java.net.URL;
import java.util.Arrays;
import java.util.ResourceBundle;

import static mplayer4anime.ui.landing.panes.PaneType.*;

public class LandingController implements Initializable {

    private static final int MAX_RECENT_PLAYLISTS = 10;

    @FXML
    private ControllerPane mkvPaneController, mkaPaneController;
    @FXML
    private ControllerPaneSubtitles subPaneController;
    @FXML
    private PlayerToolbarController playerToolbarController;
    @FXML
    private Label statusLbl;
    @FXML
    private Menu recentlyOpenedMenu;
    @FXML
    private MenuItem saveMenuItem, saveAsMenuItem;
    @FXML
    private MenuItem openMenuItem, closeMenuItem, settingsMenuItem, infoMenuItem;
    @FXML
    private MenuItem cleanAllRecentlyOpenedMenuItem;
    @FXML
    private TabPane tabPane;

    private final AppPreferences appPreferences = AppPreferences.get();

    private ResourceBundle resourceBundle;
    private String currentPlaylistLocation;
    private Playlists playlists;
    private HostServices hostServices;
    private PlayerService playerService;

    public void setHostServices(HostServices hostServices) {
        this.hostServices = hostServices;
    }

    // If application started with playlist passed as an argument, then we'll try to load it (if it's valid).
    public void setPlaylistAsArgument(String playlist) {
        var jsonStorage = playlists.readQuiet(new File(playlist));
        setAllLists(jsonStorage);
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        this.resourceBundle = resourceBundle;
        playlists = new Playlists(resourceBundle);

        openMenuItem.setOnAction(_ -> setAllLists(playlists.openFileChooser()));
        saveMenuItem.setOnAction(_ -> savePlaylist());
        saveAsMenuItem.setOnAction(_ -> savePlaylistAs());
        closeMenuItem.setOnAction(_ -> ((Stage) tabPane.getScene().getWindow()).close());
        settingsMenuItem.setOnAction(_ -> new SettingsWindow(this::updateAfterSettingsChanged));
        infoMenuItem.setOnAction(_ -> new AboutWindow(hostServices));
        cleanAllRecentlyOpenedMenuItem.setOnAction(_ ->
                recentlyOpenedMenu.getItems().remove(0, recentlyOpenedMenu.getItems().size() -2));

        mkvPaneController.setPaneType(VIDEO);
        mkaPaneController.setPaneType(AUDIO);
        subPaneController.setPaneType(SUBTITLES);

        // When the user adds videos, look for external audio/subtitle files next to them
        mkvPaneController.setOnFilesAdded(this::importExternalMedia);

        // Disable Save/Save as if there is no video in the corresponding panes
        var saveActionsDisabled = Bindings.isEmpty(mkvPaneController.getPaneFileList());
        saveMenuItem.disableProperty().bind(saveActionsDisabled);
        saveAsMenuItem.disableProperty().bind(saveActionsDisabled);

        // Set default list of encodings of the subtitles files:
        subPaneController.setEncodings(appPreferences.getSubsEncodingList(), appPreferences.getLastTimeUsedSubsEncoding());

        // If subtitles should be opened first, per user's settings let's show it first
        if (appPreferences.getSubtitlesFirst()) {
            tabPane.getSelectionModel().select(1);  // 0 is mka 1 is subs
        }

        var recentPlaylists = appPreferences.getRecentPlaylists();
        for (int i = recentPlaylists.length - 1; i >= 0; i--) {
            if (recentPlaylists[i].isEmpty())
                continue;
            addRecentlyOpened(recentPlaylists[i]);
        }
        playerService = new PlayerService(appPreferences.getBackendEngine(), resourceBundle);

        playerToolbarController.initializeMainUiController(playerService, mkvPaneController, mkaPaneController, subPaneController);

        // Any change of the session content or selection updates the auto-saved snapshot,
        // so the next start (even after a crash or a kill) reopens what the user was working with.
        var persistOnListChange = (ListChangeListener<File>) _ -> persistSession();
        mkvPaneController.getPaneFileList().addListener(persistOnListChange);
        mkaPaneController.getPaneFileList().addListener(persistOnListChange);
        subPaneController.getPaneFileList().addListener(persistOnListChange);
        var persistOnSelectionChange = (ChangeListener<Number>) (_, _, _) -> persistSession();
        mkvPaneController.getSelectedIndexProperty().addListener(persistOnSelectionChange);
        mkaPaneController.getSelectedIndexProperty().addListener(persistOnSelectionChange);
        subPaneController.getSelectedIndexProperty().addListener(persistOnSelectionChange);

        if (appPreferences.getOpenLatestPlaylistOnStart())
            loadLatestPlaylist();
    }

    private void loadLatestPlaylist() {
        try {
            var session = SessionStorage.load();
            if (session != null) {
                applySession(session);
                return;
            }
            // Fallback for a first start after the session snapshot was introduced:
            // reopen the last saved/opened .alpr and the selections stored with it
            var recentPlaylist = appPreferences.getRecentPlaylist();
            if ("".equals(recentPlaylist))
                return;
            var jsonStorage = playlists.readQuiet(new File(recentPlaylist));
            if (jsonStorage == null)
                return;
            setAllLists(jsonStorage);
            // Same rule as applySession: prefer the last played video for the video pane
            var lastPlayed = appPreferences.getLatestPlayedVideo();
            var videoSelection = -1;
            if (!lastPlayed.isEmpty() && jsonStorage.getVideo() != null)
                for (var i = 0; i < jsonStorage.getVideo().length; i++)
                    if (lastPlayed.equals(jsonStorage.getVideo()[i])) {
                        videoSelection = i;
                        break;
                    }
            mkvPaneController.setSelected(videoSelection >= 0
                    ? videoSelection
                    : appPreferences.getLatestPositionVideo());
            mkaPaneController.setSelected(appPreferences.getLatestPositionAudio());
            subPaneController.setSelected(appPreferences.getLatestPositionSubs());
            persistSession();
        }
        catch (Exception ignore) {
        }
    }

    /**
     * Reopen the snapshot of the previous session: all three panes and their selections.
     * The video selection prefers the file that was played last over the selection saved
     * at shutdown: the user may have clicked another entry without playing it, and the
     * Play button should still continue the last watched video from its saved position.
     */
    private void applySession(SessionStorage session) {
        // When the session came from a saved playlist, hand it to Playlists as well,
        // so a later Save overwrites that very file instead of asking for a new one
        if (session.getPlaylistLocation() != null && !session.getPlaylistLocation().isEmpty())
            playlists.readQuiet(new File(session.getPlaylistLocation()));
        setAllLists(new JsonStorage(session.getVideo(), session.getAudio(),
                session.getSubs(), session.getSubEncoding()));

        var videoSelection = indexOfLastPlayedVideo(session);
        if (videoSelection < 0)
            videoSelection = session.getVideoSelection();
        mkvPaneController.setSelected(videoSelection);
        mkaPaneController.setSelected(session.getAudioSelection());
        subPaneController.setSelected(session.getSubsSelection());
        // Final state after the selections are applied; covers the case where a selection
        // did not fire a change event (already selected)
        persistSession();
    }

    // Index of the last played video inside the session's video list, or -1 when it is unknown or absent
    private int indexOfLastPlayedVideo(SessionStorage session) {
        var lastPlayed = appPreferences.getLatestPlayedVideo();
        if (lastPlayed.isEmpty() || session.getVideo() == null)
            return -1;
        for (var i = 0; i < session.getVideo().length; i++)
            if (lastPlayed.equals(session.getVideo()[i]))
                return i;
        return -1;
    }

    // Store the current session content and selections to the auto-saved snapshot
    private void persistSession() {
        new SessionStorage(
                mkvPaneController.getElements(),
                mkaPaneController.getElements(),
                subPaneController.getElements(),
                subPaneController.getEncoding(),
                currentPlaylistLocation,
                mkvPaneController.getSelected(),
                mkaPaneController.getSelected(),
                subPaneController.getSelected()).save();
    }

    // Will be used to store lists previously opened.
    // Linkage established by onHidden in MainFX.java class
    public void shutdown() {
        appPreferences.setLastTimeUsedSubsEncoding(subPaneController.getEncoding());
        playerToolbarController.shutdown();
        // Remember the playback position of the current video, so it can be resumed on the next start
        playerToolbarController.persistLivePosition();
        // Stop the player so its window (e.g. the mpv one) closes together with the app
        playerService.dispose();

        persistRecentPlaylists();

        appPreferences.setLatestPositionVideo(mkvPaneController.getSelected());
        appPreferences.setLatestPositionAudio(mkaPaneController.getSelected());
        appPreferences.setLatestPositionSubs(subPaneController.getSelected());

        persistSession();

        Platform.exit();
    }

    // Store the recently opened playlist list (the menu minus its separator and Clean button)
    private void persistRecentPlaylists() {
        var storeRecentArr = new String[10];
        for (var i = 0; i < recentlyOpenedMenu.getItems().size() - 2 && !(i > 9); i++) {       // Don't take separator and Clean button
            storeRecentArr[i] = (String) recentlyOpenedMenu.getItems().get(i).getUserData();
        }
        appPreferences.setRecentPlaylists(storeRecentArr);
    }

    // Get event that notify application in case some settings has been changed
    // This function is called from SettingsController after user updates required fields.
    private void updateAfterSettingsChanged() {
        /* update list of encoding */
        subPaneController.setEncodings(appPreferences.getSubsEncodingList(), null);
        // In case of application failure should be better to save this immediately
        appPreferences.setLastTimeUsedSubsEncoding(subPaneController.getEncoding());
        // A changed backend is applied to the player immediately, no restart required
        playerService.switchEngine(appPreferences.getBackendEngine());
        // So is a changed theme
        Themes.apply(tabPane.getScene(), appPreferences.getTheme());
    }

    // Called when the user adds video files: search for external audio
    // and subtitle files in the same folders and import them (asking
    // the user which collection to take when there is more than one)
    private void importExternalMedia(File[] videoFiles) {
        if (!appPreferences.getAutoImportExternalFiles())
            return;
        importExternalMediaFor(AUDIO, videoFiles);
        importExternalMediaFor(SUBTITLES, videoFiles);
    }

    private void importExternalMediaFor(PaneType targetPane, File[] videoFiles) {
        var collections = MediaCollectionFinder.findCollections(
                Arrays.asList(videoFiles), appPreferences.getExtensionsForPane(targetPane));
        if (collections.isEmpty())
            return;

        var collection = collections.size() == 1 ?
                collections.getFirst() :
                new CollectionSelectionDialog(
                        (Stage) tabPane.getScene().getWindow(),
                        resourceBundle,
                        targetPane.getResourceKey(),
                        collections).showAndWait().orElse(null);
        if (collection == null)
            return;

        var targetController = targetPane == AUDIO ? mkaPaneController : subPaneController;
        var targetList = targetController.getPaneFileList();
        var files = collection.files();
        Arrays.sort(files);

        var firstNewIndex = -1;
        for (var file : files) {
            if (!targetList.contains(file)) {
                if (firstNewIndex < 0)
                    firstNewIndex = targetList.size();
                targetList.add(file);
            }
        }
        if (firstNewIndex >= 0)
            targetController.setSelected(firstNewIndex);
    }

    private void setAllLists(JsonStorage jsonStorage) {
        if (jsonStorage != null) {
            mkvPaneController.setFiles(jsonStorage.getVideo());
            mkaPaneController.setFiles(jsonStorage.getAudio());
            subPaneController.setFiles(jsonStorage.getSubs());
            subPaneController.selectEncodingValue(jsonStorage.getSubEncoding(), appPreferences);

            currentPlaylistLocation = playlists.getPlaylistLocation();
            // An auto-restored session may not come from a saved playlist: nothing to show or remember then
            if (currentPlaylistLocation != null && !currentPlaylistLocation.isEmpty()) {
                statusLbl.setText(currentPlaylistLocation);
                addRecentlyOpened(currentPlaylistLocation);
            }
            else {
                statusLbl.setText("");
            }
            // Persist here as well: the list-change listener fires while the panes are still
            // half-applied and currentPlaylistLocation is not updated yet
            persistSession();
        }
    }

    private void savePlaylist() {
        if (mkvPaneController.getElementsSize() == 0) {
            ServiceWindow.getErrorNotification(resourceBundle.getString("Error"),
                    resourceBundle.getString("ErrorUnableToSaveEmptyPlaylist"));
            return;
        }
        var jsonStorage = new JsonStorage(
                mkvPaneController.getElements(),
                mkaPaneController.getElements(),
                subPaneController.getElements(),
                subPaneController.getEncoding());
        if (playlists.save(jsonStorage)) {
            currentPlaylistLocation = playlists.getPlaylistLocation();
            statusLbl.setText(currentPlaylistLocation);    //TODO: update header of the application to include this?
            addRecentlyOpened(currentPlaylistLocation);
            persistSession();                             // the session now originates from this file
        }
    }

    private void savePlaylistAs() {
        if (mkvPaneController.getElementsSize() == 0) {
            ServiceWindow.getErrorNotification(resourceBundle.getString("Error"),
                    resourceBundle.getString("ErrorUnableToSaveEmptyPlaylist"));
            return;
        }

        var jsonStorage = new JsonStorage(
                mkvPaneController.getElements(),
                mkaPaneController.getElements(),
                subPaneController.getElements(),
                subPaneController.getEncoding());
        if (playlists.saveAs(jsonStorage)) {
            currentPlaylistLocation = playlists.getPlaylistLocation();
            statusLbl.setText(currentPlaylistLocation);    //TODO: update header of the application to include this?
            addRecentlyOpened(currentPlaylistLocation);
            persistSession();                             // the session now originates from this file
        }
    }

    private void addRecentlyOpened(String playlistPath) {
        var items = recentlyOpenedMenu.getItems();
        var existing = items.stream()
                .filter(item -> playlistPath.equals(item.getUserData()))
                .findFirst();
        if (existing.isPresent()) {
            items.remove(existing.get());
            items.addFirst(existing.get());
            return;
        }

        var playListName = playlistPath.substring(
                playlistPath.lastIndexOf(File.separator) + 1, playlistPath.lastIndexOf("."));
        var menuItem = new MenuItem();
        menuItem.setText(playListName);
        menuItem.setUserData(playlistPath);
        menuItem.setOnAction(_ ->
                setAllLists(playlists.read(new File(playlistPath))));
        // The menu always ends with 2 fixed items (separator + "Clean all").
        // Keep at most MAX_RECENT_PLAYLISTS playlists, evicting the oldest.
        if (items.size() - 2 >= MAX_RECENT_PLAYLISTS)
            items.remove(items.size() - 3);    // oldest playlist sits just before the separator
        items.addFirst(menuItem);
        // Store right away, not only at shutdown: the list survives crashes too
        persistRecentPlaylists();
    }
}
