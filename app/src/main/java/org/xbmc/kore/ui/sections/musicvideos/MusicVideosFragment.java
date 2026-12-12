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
package org.xbmc.kore.ui.sections.musicvideos;

import android.content.Context;
import android.os.Bundle;
import androidx.annotation.NonNull;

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
 * Tabs with Kodi's own music video library views (the videodb://musicvideos/ folders Kodi shows in its
 * Videos > Music videos screen). Each tab is a Files list, so taps get the same "queue / play next / replace"
 * choice, sorting, filter, A-Z strip, cache and item menu as the Files section.
 */
public class MusicVideosFragment extends AbstractTabsFragment implements OnBackPressedListener {

    private static final String ROOT = "videodb://musicvideos/";

    @Override
    protected TabsAdapter createTabsAdapter(DataHolder dataHolder) {
        return new TabsAdapter(this)
                .addTab(MediaFileListFragment.class, args("titles/", R.string.mv_all), R.string.mv_all, 1)
                .addTab(MediaFileListFragment.class, args("artists/", R.string.artists), R.string.artists, 2)
                .addTab(MediaFileListFragment.class, args("genres/", R.string.genres), R.string.genres, 3)
                .addTab(MediaFileListFragment.class, args("albums/", R.string.albums), R.string.albums, 4)
                .addTab(MediaFileListFragment.class, args("years/", R.string.mv_years), R.string.mv_years, 5)
                .addTab(MediaFileListFragment.class, args("tags/", R.string.mv_tags), R.string.mv_tags, 6);
    }

    private Bundle args(String view, int label) {
        Bundle args = new Bundle();
        args.putString(MediaFileListFragment.MEDIA_TYPE, Files.Media.VIDEO);
        args.putParcelable(MediaFileListFragment.SORT_METHOD,
                           new ListType.Sort(ListType.Sort.SORT_METHOD_LABEL, true, true));
        // A root location: no ".." above it, Back leaves the section
        args.putParcelable(MediaFileListFragment.CURRENT_LOCATION,
                           new FileLocation(getString(label), ROOT + view, true, null, true));
        return args;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof BaseMediaActivity) ((BaseMediaActivity) context).setBackPressedListener(this);
    }

    @Override
    public boolean onBackPressed() {
        // Up one folder (e.g. from an artist back to the artists), if possible
        MediaFileListFragment frag = (MediaFileListFragment) getCurrentSelectedFragment();
        return (frag != null) && frag.navigateToParentDir();
    }

    @Override
    protected boolean shouldRememberLastTab() {
        return true;
    }
}
