/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.ui.sections.remote;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import androidx.annotation.Nullable;

import org.xbmc.kore.Settings;
import org.xbmc.kore.ui.sections.addon.AddonsActivity;
import org.xbmc.kore.ui.sections.audio.MusicActivity;
import org.xbmc.kore.ui.sections.favourites.FavouritesActivity;
import org.xbmc.kore.ui.sections.file.FileActivity;
import org.xbmc.kore.ui.sections.musicvideos.MusicVideosActivity;
import org.xbmc.kore.ui.sections.playlists.PlaylistsActivity;
import org.xbmc.kore.ui.sections.video.MoviesActivity;
import org.xbmc.kore.ui.sections.video.PVRActivity;
import org.xbmc.kore.ui.sections.video.TVShowsActivity;
import org.xbmc.kore.ui.sections.weather.WeatherActivity;

/**
 * The "start screen" setting: which section the app opens with when started from the launcher.
 * The remote screen stays underneath, so Back from the start section goes to it.
 */
public final class StartScreen {
    private StartScreen() { }

    /** Only a fresh start from the launcher, not a restore, a notification, or the drawer */
    private static boolean freshLauncherStart(Activity activity, @Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) return false;
        Intent intent = activity.getIntent();
        return intent != null && Intent.ACTION_MAIN.equals(intent.getAction()) &&
               intent.hasCategory(Intent.CATEGORY_LAUNCHER);
    }

    /**
     * Page of the remote screen to show
     * @param page What was asked for (RemoteActivity.EXTRA_START_PAGE), or -1
     */
    public static int remotePage(Activity activity, @Nullable Bundle savedInstanceState, int page,
                                 int nowPlayingPage, int remotePage, int playlistPage) {
        if (page >= 0) return page;
        if (!freshLauncherStart(activity, savedInstanceState)) return remotePage;
        switch (Settings.getStartScreen(activity)) {
            case Settings.START_NOW_PLAYING: return nowPlayingPage;
            case Settings.START_PLAYLIST: return playlistPage;
            default: return remotePage;
        }
    }

    /** Opens the start section on top of the remote screen, if the setting asks for one */
    public static void openSection(Activity activity, @Nullable Bundle savedInstanceState) {
        if (!freshLauncherStart(activity, savedInstanceState)) return;
        Class<? extends Activity> section = sectionFor(Settings.getStartScreen(activity));
        if (section == null) return;
        activity.startActivity(new Intent(activity, section));
        activity.overridePendingTransition(0, 0);
    }

    @Nullable
    private static Class<? extends Activity> sectionFor(String setting) {
        switch (setting) {
            case Settings.START_FILES: return FileActivity.class;
            case Settings.START_MOVIES: return MoviesActivity.class;
            case Settings.START_TVSHOWS: return TVShowsActivity.class;
            case Settings.START_MUSIC: return MusicActivity.class;
            case Settings.START_PVR: return PVRActivity.class;
            case Settings.START_FAVOURITES: return FavouritesActivity.class;
            case Settings.START_ADDONS: return AddonsActivity.class;
            case Settings.START_WEATHER: return WeatherActivity.class;
            case Settings.START_MUSIC_VIDEOS: return MusicVideosActivity.class;
            case Settings.START_PLAYLISTS: return PlaylistsActivity.class;
            default: return null;
        }
    }
}
