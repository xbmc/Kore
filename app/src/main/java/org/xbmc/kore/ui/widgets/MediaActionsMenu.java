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
package org.xbmc.kore.ui.widgets;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Menu;
import android.view.View;
import android.widget.PopupMenu;
import androidx.annotation.Nullable;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostConnection;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.method.XBMC;
import org.xbmc.kore.ui.generic.LibraryEditor;
import org.xbmc.kore.ui.sections.playlists.PlaylistChooser;
import org.xbmc.kore.ui.sections.remote.RemoteActivity;
import org.xbmc.kore.ui.sections.remote.TechDetailsDialog;
import org.xbmc.kore.utils.KodiImageUrl;
import org.xbmc.kore.utils.MediaFavourites;

import java.util.Collections;
import java.util.Map;

/**
 * The ⋮ menu of the playback controls (now playing panel and remote screen):
 * Queue, File details, Add to / Remove from favourites, Edit in Kodi's library, plus Repeat and Shuffle for videos
 * (music has those as buttons already).
 */
public final class MediaActionsMenu {
    private static final int ID_QUEUE = 1001;
    private static final int ID_FILE_DETAILS = 1002;
    private static final int ID_FAVOURITE = 1003;
    private static final int ID_REPEAT = 1004;
    private static final int ID_SHUFFLE = 1005;
    private static final int ID_LIBRARY_EDIT = 1006;
    private static final int ID_ADD_TO_PLAYLIST = 1007;

    private static final String FILE = "Player.Filenameandpath";
    private static final String TITLE = "Player.Title";
    private static final String VIDEO_ARTIST = "VideoPlayer.Artist";
    private static final String MUSIC_ARTIST = "MusicPlayer.Artist";
    private static final String THUMB = "Player.Art(thumb)";

    private MediaActionsMenu() { }

    /**
     * Asks Kodi what's playing (and whether it's a favourite already), then shows the menu
     */
    public static void show(final Context context, final View anchor, final boolean isVideo,
                            final Runnable onRepeat, final Runnable onShuffle) {
        final HostConnection connection = HostManager.getInstance(context).getConnection();
        final Handler handler = new Handler(Looper.getMainLooper());

        new XBMC.GetInfoLabels(FILE, TITLE, VIDEO_ARTIST, MUSIC_ARTIST, THUMB)
                .execute(connection, new ApiCallback<Map<String, String>>() {
            @Override
            public void onSuccess(final Map<String, String> labels) {
                final String path = labels.get(FILE);
                if (TextUtils.isEmpty(path)) {
                    showPopup(context, anchor, isVideo, labels, null, onRepeat, onShuffle);
                    return;
                }
                MediaFavourites.isFavourite(context, path, isFavourite ->
                        showPopup(context, anchor, isVideo, labels, isFavourite, onRepeat, onShuffle));
            }

            @Override
            public void onError(int errorCode, String description) {
                showPopup(context, anchor, isVideo, Collections.emptyMap(), null, onRepeat, onShuffle);
            }
        }, handler);
    }

    /**
     * @param isFavourite Null when there's no file to add (favourite entry hidden)
     */
    private static void showPopup(final Context context, final View anchor, final boolean isVideo,
                                  final Map<String, String> labels, @Nullable final Boolean isFavourite,
                                  final Runnable onRepeat, final Runnable onShuffle) {
        if (!anchor.isAttachedToWindow()) return;

        PopupMenu popup = new PopupMenu(context, anchor);
        Menu menu = popup.getMenu();
        menu.add(Menu.NONE, ID_QUEUE, 1, R.string.playlist);
        menu.add(Menu.NONE, ID_FILE_DETAILS, 2, R.string.menu_file_details);
        if (isFavourite != null) {
            menu.add(Menu.NONE, ID_FAVOURITE, 3,
                     isFavourite ? R.string.menu_remove_favourite : R.string.menu_add_favourite);
        }
        if (!TextUtils.isEmpty(labels.get(FILE))) {
            menu.add(Menu.NONE, ID_LIBRARY_EDIT, 4, R.string.menu_library_edit);
            // Playlists are tags in Kodi's video library: music videos and films
            if (isVideo) menu.add(Menu.NONE, ID_ADD_TO_PLAYLIST, 4, R.string.menu_add_to_playlist);
        }
        if (isVideo) {
            menu.add(Menu.NONE, ID_REPEAT, 5, R.string.repeat);
            menu.add(Menu.NONE, ID_SHUFFLE, 6, R.string.shuffle);
        }

        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == ID_QUEUE) {
                openQueue(context);
            } else if (id == ID_FILE_DETAILS) {
                TechDetailsDialog.show(context);
            } else if (id == ID_FAVOURITE && isFavourite != null) {
                toggleFavourite(context, labels, isFavourite, isVideo);
            } else if (id == ID_ADD_TO_PLAYLIST) {
                PlaylistChooser.forFile(context, labels.get(FILE), null, -1, labels.get(TITLE), null, null);
            } else if (id == ID_LIBRARY_EDIT) {
                LibraryEditor.editFile(context, labels.get(FILE), isVideo ? "video" : "music");
            } else if (id == ID_REPEAT) {
                onRepeat.run();
            } else if (id == ID_SHUFFLE) {
                onShuffle.run();
            }
            return true;
        });
        popup.show();
    }

    /** Shows the queue page: switches tab when already on the remote screen, opens it otherwise */
    private static void openQueue(Context context) {
        Activity activity = findActivity(context);
        if (activity instanceof RemoteActivity) {
            ((RemoteActivity) activity).showPage(RemoteActivity.PAGE_PLAYLIST);
        } else {
            Intent intent = new Intent(context, RemoteActivity.class)
                    .putExtra(RemoteActivity.EXTRA_START_PAGE, RemoteActivity.PAGE_PLAYLIST);
            if (activity == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        }
    }

    private static void toggleFavourite(final Context context, Map<String, String> labels,
                                        final boolean wasFavourite, boolean isVideo) {
        String path = labels.get(FILE);
        if (TextUtils.isEmpty(path)) return;

        String title = labels.get(TITLE);
        String artist = isVideo ? labels.get(VIDEO_ARTIST) : labels.get(MUSIC_ARTIST);
        if (TextUtils.isEmpty(title)) {
            int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
            title = slash >= 0 ? path.substring(slash + 1) : path;
        }
        if (!TextUtils.isEmpty(artist) && !title.contains(artist)) title = artist + " – " + title;

        String thumb = labels.get(THUMB);
        if (TextUtils.isEmpty(thumb)) {
            thumb = KodiImageUrl.fromFile(path, isVideo ? KodiImageUrl.TYPE_VIDEO : KodiImageUrl.TYPE_MUSIC);
        }

        MediaFavourites.toggle(context, title, path, thumb, wasFavourite);
    }

    @Nullable
    private static Activity findActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
