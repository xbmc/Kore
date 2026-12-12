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
package org.xbmc.kore.ui.sections.playlists;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.xbmc.kore.R;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.jsonrpc.type.ListType;
import org.xbmc.kore.ui.AbstractTabsFragment;
import org.xbmc.kore.ui.BaseMediaActivity;
import org.xbmc.kore.ui.OnBackPressedListener;
import org.xbmc.kore.ui.sections.file.MediaFileListFragment.FileLocation;
import org.xbmc.kore.ui.sections.file.MediaFileListFragment;
import org.xbmc.kore.utils.TabsAdapter;

/**
 * A playlist's videos, shown through Kodi's own library views of the tag (videodb://musicvideos/tags/N/),
 * so they get the Files list's play/queue choice, sorting, filter, A-Z strip and item menu. A tab per kind of item
 * on it (music videos, films); the tab strip is hidden when there's only one.
 */
public class PlaylistContentFragment extends AbstractTabsFragment implements OnBackPressedListener {
    private int tabCount;

    @Override
    protected TabsAdapter createTabsAdapter(DataHolder dataHolder) {
        Bundle a = getArguments() != null ? getArguments() : new Bundle();
        String name = a.getString(PlaylistActivity.EXTRA_NAME, "");
        int musicVideoTag = a.getInt(PlaylistActivity.EXTRA_MUSIC_VIDEO_TAG, -1);
        int movieTag = a.getInt(PlaylistActivity.EXTRA_MOVIE_TAG, -1);
        String kodiPath = a.getString(PlaylistActivity.EXTRA_KODI_PATH);
        String kodiMedia = a.getString(PlaylistActivity.EXTRA_KODI_MEDIA);

        TabsAdapter tabs = new TabsAdapter(this);
        tabCount = 0;
        if (kodiPath != null) {
            String media = "music".equals(kodiMedia) ? Files.Media.MUSIC : Files.Media.VIDEO;
            tabs.addTab(MediaFileListFragment.class, args(name, kodiPath, media, null), R.string.playlists, 1);
            tabCount++;
        }
        if (musicVideoTag > 0) {
            tabs.addTab(MediaFileListFragment.class,
                        args(name, "videodb://musicvideos/tags/" + musicVideoTag + "/", Files.Media.VIDEO, name),
                        R.string.section_music_videos, 2);
            tabCount++;
        }
        if (movieTag > 0) {
            tabs.addTab(MediaFileListFragment.class,
                        args(name, "videodb://movies/tags/" + movieTag + "/", Files.Media.VIDEO, name),
                        R.string.movies, 3);
            tabCount++;
        }
        return tabs;
    }

    private static Bundle args(String name, String path, String media, @Nullable String playlist) {
        Bundle args = new Bundle();
        args.putString(MediaFileListFragment.MEDIA_TYPE, media);
        args.putParcelable(MediaFileListFragment.SORT_METHOD,
                           new ListType.Sort(ListType.Sort.SORT_METHOD_LABEL, true, true));
        // A root location: no ".." above it, Back leaves the playlist
        args.putParcelable(MediaFileListFragment.CURRENT_LOCATION, new FileLocation(name, path, true, null, true));
        // Lets the item menu offer "Remove from playlist"
        if (playlist != null) args.putString(MediaFileListFragment.TAG_PLAYLIST, playlist);
        return args;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        View tabLayout = view.findViewById(R.id.tab_layout);
        if (tabLayout != null && tabCount <= 1) tabLayout.setVisibility(View.GONE);
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof BaseMediaActivity) ((BaseMediaActivity) context).setBackPressedListener(this);
    }

    @Override
    public boolean onBackPressed() {
        MediaFileListFragment frag = (MediaFileListFragment) getCurrentSelectedFragment();
        return (frag != null) && frag.navigateToParentDir();
    }

    @Override
    protected boolean shouldRememberLastTab() {
        return false;
    }
}
