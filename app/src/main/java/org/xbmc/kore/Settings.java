/*
 * Copyright 2015 Synced Synapse. All rights reserved.
 *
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
package org.xbmc.kore;

import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import android.text.format.DateUtils;

import org.xbmc.kore.ui.sections.file.FileListView;
import org.xbmc.kore.utils.LogUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Class that contains various constants and the keys for settings stored in shared preferences
 */
public class Settings {
    private static final String TAG = LogUtils.makeLogTag(Settings.class);

    /**
     * The update interval for the records in the DB. If the last update is older than this value
     * a refresh will be triggered. Applicable to TV Shows and Movies.
     */
//    public static final long DB_UPDATE_INTERVAL = 12 * DateUtils.HOUR_IN_MILLIS;
    public static final long DB_UPDATE_INTERVAL = 5 * DateUtils.MINUTE_IN_MILLIS;

    // Sort orders
    public static final int SORT_BY_NAME = 0,
            SORT_BY_DATE_ADDED = 1,
            SORT_BY_RATING = 2,
            SORT_BY_YEAR = 3,
            SORT_BY_LENGTH = 4,
            SORT_BY_ALBUM = 5,
            SORT_BY_ARTIST = 6,
            SORT_BY_ARTIST_YEAR = 7,
            SORT_BY_LAST_PLAYED = 8,
            UNSORTED = 9;

    /**
     * Preferences keys.
     * Some of these settings are automatically managed by the Preferences mechanism.
     * Make sure these are the same as in preferences.xml
     */

    //Theme color and variant constants, keep in sync to the defined in arrays.xml
    public static final String THEME_VARIANT_LIGHT = "light", THEME_VARIANT_DARK = "dark", THEME_VARIANT_SYSTEM = "auto";
    public static final String THEME_COLOR_KORE = "kore", THEME_COLOR_GREEN = "green",
            THEME_COLOR_YELLOW = "yellow", THEME_COLOR_PURPLE = "purple", THEME_COLOR_SYSTEM = "system_colors";

    // Theme
    public static final String KEY_PREF_THEME_COLOR = "pref_theme_color";
    public static final String DEFAULT_PREF_THEME_COLOR = THEME_COLOR_KORE;

    public static final String KEY_PREF_THEME_VARIANT = "pref_theme_variant";
    public static final String DEFAULT_PREF_THEME_VARIANT = THEME_VARIANT_SYSTEM;

    // Switch to remote
    public static final String KEY_PREF_SWITCH_TO_REMOTE_AFTER_MEDIA_START = "pref_switch_to_remote_after_media_start";
    public static final boolean DEFAULT_PREF_SWITCH_TO_REMOTE_AFTER_MEDIA_START = true;

    // Keep remote activity above lockscreen
    public static final String KEY_PREF_KEEP_REMOTE_ABOVE_LOCKSCREEN = "pref_keep_remote_above_lockscreen";
    public static final boolean DEFAULT_KEY_PREF_KEEP_REMOTE_ABOVE_LOCKSCREEN = false;

    // Keep screen on when on the remote activity
    public static final String KEY_PREF_KEEP_SCREEN_ON = "pref_keep_screen_on";
    public static final boolean DEFAULT_KEY_PREF_KEEP_SCREEN_ON = false;

    // Show now playing panel
    public static final String KEY_PREF_SHOW_NOW_PLAYING_PANEL = "pref_show_nowplayingpanel";
    public static final boolean DEFAULT_PREF_SHOW_NOW_PLAYING_PANEL = true;

    // Pause during calls
    public static final String KEY_PREF_PAUSE_DURING_CALLS = "pref_pause_during_calls";
    public static final boolean DEFAULT_PREF_PAUSE_DURING_CALLS = false;

    // Other keys used in preferences.xml
    public static final String KEY_PREF_ABOUT = "pref_about";

    // Filter watched movies on movie list
    public static final String KEY_PREF_MOVIES_FILTER_HIDE_WATCHED = "movies_filter_hide_watched";
    public static final boolean DEFAULT_PREF_MOVIES_FILTER_HIDE_WATCHED = false;

    // Sort order on movies
    public static final String KEY_PREF_MOVIES_SORT_ORDER = "movies_sort_order";
    public static final int DEFAULT_PREF_MOVIES_SORT_ORDER = SORT_BY_NAME;

    // Show watched status on movie list
    public static final String KEY_PREF_MOVIES_SHOW_WATCHED_STATUS = "movies_show_watched_status";
    public static final boolean DEFAULT_PREF_MOVIES_SHOW_WATCHED_STATUS = true;

    // Show watched status on movie list
    public static final String KEY_PREF_MOVIES_SHOW_RATING = "movies_show_rating";
    public static final boolean DEFAULT_PREF_MOVIES_SHOW_RATING = true;

    // Sort order on albums
    public static final String KEY_PREF_ALBUMS_SORT_ORDER = "albums_sort_order";
    public static final int DEFAULT_PREF_ALBUMS_SORT_ORDER = SORT_BY_ALBUM;

    // Ignore articles on movie sorting
    public static final String KEY_PREF_MOVIES_IGNORE_PREFIXES = "movies_ignore_prefixes";
    public static final boolean DEFAULT_PREF_MOVIES_IGNORE_PREFIXES = false;

    // Filter watched tv shows on tvshows list
    public static final String KEY_PREF_TVSHOWS_FILTER_HIDE_WATCHED = "tvshows_filter_hide_watched";
    public static final boolean DEFAULT_PREF_TVSHOWS_FILTER_HIDE_WATCHED = false;

    // Filter watched episodes on episodes list
    public static final String KEY_PREF_TVSHOW_EPISODES_FILTER_HIDE_WATCHED = "tvshow_episodes_filter_hide_watched";
    public static final boolean DEFAULT_PREF_TVSHOW_EPISODES_FILTER_HIDE_WATCHED = false;

    // Sort order on tv shows
    public static final String KEY_PREF_TVSHOWS_SORT_ORDER = "tvshows_sort_order";
    public static final int DEFAULT_PREF_TVSHOWS_SORT_ORDER = SORT_BY_NAME;

    // Ignore articles on tv show sorting
    public static final String KEY_PREF_TVSHOWS_IGNORE_PREFIXES = "tvshows_ignore_prefixes";
    public static final boolean DEFAULT_PREF_TVSHOWS_IGNORE_PREFIXES = false;

    // Show watched status on movie list
    public static final String KEY_PREF_TVSHOWS_SHOW_WATCHED_STATUS = "tvshows_show_watched_status";
    public static final boolean DEFAULT_PREF_TVSHOWS_SHOW_WATCHED_STATUS = true;

    // Filter watched pvr recordings on movie list
    public static final String KEY_PREF_PVR_RECORDINGS_FILTER_HIDE_WATCHED = "pvr_recordings_filter_hide_watched";
    public static final boolean DEFAULT_PREF_PVR_RECORDINGS_FILTER_HIDE_WATCHED = false;

    // Sort order on pvr recordings
    public static final String KEY_PREF_PVR_RECORDINGS_SORT_ORDER = "pvr_recordings_sort_order";
    public static final int DEFAULT_PREF_PVR_RECORDINGS_SORT_ORDER = UNSORTED;

    // Filter disabled addons on addons list
    public static final String KEY_PREF_ADDONS_FILTER_HIDE_DISABLED = "addons_filter_hide_disabled";
    public static final boolean DEFAULT_PREF_ADDONS_FILTER_HIDE_DISABLED = false;

    // Use hardware volume keys to control volume
    public static final String USE_HW_VOL_KEYS_NEVER = "never", USE_HW_VOL_KEYS_ALWAYS = "always",
            USE_HW_VOL_KEYS_WHEN_IN_FOREGROUND = "when_in_foreground";

    public static final String KEY_PREF_USE_HW_VOL_KEYS = "pref_use_hw_vol_keys";
    public static final String DEFAULT_PREF_USE_HW_VOL_KEYS = USE_HW_VOL_KEYS_NEVER;

    // Vibrate on remote button press
    public static final String KEY_PREF_VIBRATE_REMOTE_BUTTONS = "pref_vibrate_remote_buttons";
    public static final boolean DEFAULT_PREF_VIBRATE_REMOTE_BUTTONS = false;

    // Current host id
    public static final String KEY_PREF_CURRENT_HOST_ID = "current_host_id";
    public static final int DEFAULT_PREF_CURRENT_HOST_ID = -1;

    public static final String KEY_PREF_REMOTE_BAR_ITEMS = "pref_remote_bar_items";
    public static String getRemoteBarItemsPrefKey(int hostId) {
        return Settings.KEY_PREF_REMOTE_BAR_ITEMS + hostId;
    }

    public static final String KEY_PREF_ALWAYS_SENDTOKODI_ADDON = "pref_always_sendtokodi_addon";
    public static final boolean DEFAULT_PREF_ALWAYS_SENDTOKODI_ADDON = false;

    public static final String KEY_PREF_YOUTUBE_ADDON_ID = "pref_youtube_addon_id";
    public static final String DEFAULT_PREF_YOUTUBE_ADDON_ID = "plugin.video.youtube";

    public static final String KEY_PREF_NAV_DRAWER_ITEMS = "pref_nav_drawer_items";
    public static String getNavDrawerItemsPrefKey(int hostId) {
        return Settings.KEY_PREF_NAV_DRAWER_ITEMS + hostId;
    }

    public static final String KEY_PREF_DOWNLOAD_TYPES = "pref_download_conn_types";

    public static final String KEY_PREF_SINGLE_COLUMN = "pref_single_multi_column";
    public static final boolean DEFAULT_PREF_SINGLE_COLUMN = false;

    public static final String KEY_PREF_LANGUAGE = "pref_language";
    public static final String KEY_PREF_SELECTED_LANGUAGE = "pref_selected_language";

    /**
     * Determines the bit flags used by {@link DownloadManager.Request} to correspond to the enabled network connections
     * from the settings screen.
     * @return {@link DownloadManager.Request} network types bit flags that are enabled or 0 if none are enabled
     */
    public static int allowedDownloadNetworkTypes(Context context) {
        SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(context);
        Set<String> connPrefs = sharedPref.getStringSet(Settings.KEY_PREF_DOWNLOAD_TYPES,
                                                        new HashSet<>(Arrays.asList(new String[]{"0"})));
        int result = 0; // default none
        for(String pref : connPrefs) {
            switch( Integer.parseInt(pref) ) {
                case 0:
                    result |= DownloadManager.Request.NETWORK_WIFI;
                    break;
                case 1:
                    result |= DownloadManager.Request.NETWORK_MOBILE;
                    break;
                case 2: // currently -1 means all network types in DownloadManager
                    result |= ~0;
            }
        }
        return result;
    }

    /**
     * Keys for bookmarked addons stored in preferences
     */
    private static final String KEY_PREF_BOOKMARKED_ADDONS = "bookmarked";
    public static String getBookmarkedAddonsPrefKey(int hostId) {
        return Settings.KEY_PREF_BOOKMARKED_ADDONS + hostId;
    }
    private static final String KEY_PREF_NAME_BOOKMARKED_ADDON = "name_";
    public static String getNameBookmarkedAddonsPrefKey(int hostId) {
        return Settings.KEY_PREF_NAME_BOOKMARKED_ADDON + hostId + "_";
    }
    public static final String DEFAULT_PREF_NAME_BOOKMARKED_ADDON = "Content";

    /**
     * Returns a theme resource Id given the value stored in Shared Preferences
     * @param prefThemeColor Shared Preferences colour for the theme
     * @param prefThemeVariant Shared Preferences variant for the theme
     * @return Android resource id of the theme
     */
    public static int getThemeResourceId(String prefThemeColor, String prefThemeVariant) {
        switch (prefThemeColor) {
            case THEME_COLOR_YELLOW:
                switch (prefThemeVariant) {
                    case THEME_VARIANT_LIGHT:
                        return R.style.Theme_Kore_Yellow_Light;
                    case THEME_VARIANT_DARK:
                        return R.style.Theme_Kore_Yellow_Dark;
                    default:
                        return R.style.Theme_Kore_Yellow_Auto;
                }
            case THEME_COLOR_PURPLE:
                switch (prefThemeVariant) {
                    case THEME_VARIANT_LIGHT:
                        return R.style.Theme_Kore_Purple_Light;
                    case THEME_VARIANT_DARK:
                        return R.style.Theme_Kore_Purple_Dark;
                    default:
                        return R.style.Theme_Kore_Purple_Auto;
                }
            case THEME_COLOR_GREEN:
                switch (prefThemeVariant) {
                    case THEME_VARIANT_LIGHT:
                        return R.style.Theme_Kore_Green_Light;
                    case THEME_VARIANT_DARK:
                        return R.style.Theme_Kore_Green_Dark;
                    default:
                        return R.style.Theme_Kore_Green_Auto;
                }
            default:  // "kore" and "system_colors" share this
                switch (prefThemeVariant) {
                    case THEME_VARIANT_LIGHT:
                        return R.style.Theme_Kore_Default_Light;
                    case THEME_VARIANT_DARK:
                        return R.style.Theme_Kore_Default_Dark;
                    default:
                        return R.style.Theme_Kore_Default_Auto;
                }
        }
    }

    // Files section and start screen

    /** When to ask before a tap on a file in the Files section replaces the playlist */
    public static final String KEY_PREF_CONFIRM_FILE_PLAY = "pref_ask_before_replace";
    public static final String CONFIRM_ALWAYS = "always";
    public static final String CONFIRM_WHEN_PLAYING = "when_playing";
    public static final String CONFIRM_NEVER = "never";
    public static final String DEFAULT_PREF_CONFIRM_FILE_PLAY = CONFIRM_WHEN_PLAYING;

    /**
     * Previews in the Files section, generated by Kodi (video frame / embedded cover art):
     * frame = videos always show a frame of their own, other files their artwork or a generated one;
     * artwork = Kodi artwork, generated preview only when there's none; off = Kodi artwork only
     */
    public static final String KEY_PREF_FILE_PREVIEWS = "pref_file_previews";
    public static final String PREVIEWS_FRAME = "frame";
    public static final String PREVIEWS_ARTWORK = "artwork";
    public static final String PREVIEWS_OFF = "off";
    /** The video's own picture ("Video-thumb.jpg" next to it), a frame when there's none */
    public static final String PREVIEWS_OWN = "own";
    public static final String DEFAULT_PREF_FILE_PREVIEWS = PREVIEWS_OWN;

    /** Show Kodi's library, playlists and UPnP as folders at the top of the Files sources */
    public static final String KEY_PREF_SHOW_VIRTUAL_SOURCES = "pref_show_virtual_sources";
    public static final boolean DEFAULT_PREF_SHOW_VIRTUAL_SOURCES = true;

    /** Show the file modification date in the Files section */
    public static final String KEY_PREF_SHOW_FILE_DATE = "pref_show_file_date";
    public static final boolean DEFAULT_PREF_SHOW_FILE_DATE = true;

    /**
     * Files list, per Files tab (key + "_" + media type: video / music / pictures): A-Z strip on long lists,
     * filter button in the toolbar, folders sorted among the files instead of on top.
     */
    public static final String KEY_PREF_SHOW_LETTER_INDEX = "pref_show_letter_index";
    public static final String KEY_PREF_SHOW_FILTER = "pref_show_filter";
    public static final String KEY_PREF_FOLDERS_AMONG_FILES = "pref_folders_among_files";

    private static boolean perTab(Context context, String key, String mediaType, boolean defaultValue) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean fallback = prefs.getBoolean(key, defaultValue);
        return prefs.getBoolean(key + "_" + mediaType, fallback);
    }

    public static boolean showLetterIndex(Context context, String mediaType) {
        return perTab(context, KEY_PREF_SHOW_LETTER_INDEX, mediaType, true);
    }

    public static boolean showFilter(Context context, String mediaType) {
        return perTab(context, KEY_PREF_SHOW_FILTER, mediaType, true);
    }

    public static boolean foldersAmongFiles(Context context, String mediaType) {
        return perTab(context, KEY_PREF_FOLDERS_AMONG_FILES, mediaType, false);
    }

    /** Files list: sort (FileListView.SORT_*), descending, list style (FileListView.STYLE_*) */
    public static final String KEY_PREF_FILE_SORT = "pref_file_sort";
    public static final String KEY_PREF_FILE_SORT_DESC = "pref_file_sort_desc";
    public static final String KEY_PREF_FILE_LIST_STYLE = "pref_file_list_style";

    public static String getFileSort(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_PREF_FILE_SORT, FileListView.SORT_FILE);
    }

    public static boolean getFileSortDescending(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(KEY_PREF_FILE_SORT_DESC, false);
    }

    public static String getFileListStyle(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                                .getString(KEY_PREF_FILE_LIST_STYLE, FileListView.STYLE_TITLE_ARTIST);
    }

    public static void setFileView(Context context, String sort, boolean descending, String style) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                         .putString(KEY_PREF_FILE_SORT, sort)
                         .putBoolean(KEY_PREF_FILE_SORT_DESC, descending)
                         .putString(KEY_PREF_FILE_LIST_STYLE, style)
                         .apply();
    }

    /**
     * Folder listings cache: background = show the cached listing, refresh from Kodi in the background;
     * manual = show the cached listing, refresh only on pull to refresh; off = always ask Kodi
     */
    public static final String KEY_PREF_FOLDER_CACHE = "pref_folder_cache";
    public static final String FOLDER_CACHE_BACKGROUND = "background";
    public static final String FOLDER_CACHE_MANUAL = "manual";
    public static final String FOLDER_CACHE_OFF = "off";
    public static final String KEY_PREF_CLEAR_FOLDER_CACHE = "pref_clear_folder_cache";

    public static String getFolderCache(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                                .getString(KEY_PREF_FOLDER_CACHE, FOLDER_CACHE_BACKGROUND);
    }

    /** What the app opens with when started from the launcher */
    public static final String KEY_PREF_START_SCREEN = "pref_start_screen";
    public static final String START_REMOTE = "remote";
    public static final String START_NOW_PLAYING = "now_playing";
    public static final String START_PLAYLIST = "playlist";
    public static final String START_FILES = "files";
    public static final String START_MOVIES = "movies";
    public static final String START_TVSHOWS = "tvshows";
    public static final String START_MUSIC = "music";
    public static final String START_PVR = "pvr";
    public static final String START_FAVOURITES = "favourites";
    public static final String START_ADDONS = "addons";
    public static final String START_WEATHER = "weather";
    public static final String START_MUSIC_VIDEOS = "music_videos";
    public static final String START_PLAYLISTS = "playlists";

    public static String getStartScreen(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_PREF_START_SCREEN, START_REMOTE);
    }

    public static String getConfirmFilePlay(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                                .getString(KEY_PREF_CONFIRM_FILE_PLAY, DEFAULT_PREF_CONFIRM_FILE_PLAY);
    }

    public static String getFilePreviews(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                                .getString(KEY_PREF_FILE_PREVIEWS, DEFAULT_PREF_FILE_PREVIEWS);
    }

    public static boolean showVirtualSources(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                                .getBoolean(KEY_PREF_SHOW_VIRTUAL_SOURCES, DEFAULT_PREF_SHOW_VIRTUAL_SOURCES);
    }

    public static boolean showFileDate(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                                .getBoolean(KEY_PREF_SHOW_FILE_DATE, DEFAULT_PREF_SHOW_FILE_DATE);
    }
}
