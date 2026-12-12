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
import android.content.Intent;
import androidx.fragment.app.Fragment;

import org.xbmc.kore.ui.BaseMediaActivity;

/**
 * One playlist's videos
 */
public class PlaylistActivity extends BaseMediaActivity {
    static final String EXTRA_NAME = "playlist_name";
    static final String EXTRA_MUSIC_VIDEO_TAG = "playlist_mv_tag";
    static final String EXTRA_MOVIE_TAG = "playlist_movie_tag";
    static final String EXTRA_KODI_PATH = "playlist_kodi_path";
    static final String EXTRA_KODI_MEDIA = "playlist_kodi_media";

    static Intent intent(Context context, TagPlaylists.Playlist p) {
        return new Intent(context, PlaylistActivity.class)
                .putExtra(EXTRA_NAME, p.name)
                .putExtra(EXTRA_MUSIC_VIDEO_TAG, p.musicVideoTagId)
                .putExtra(EXTRA_MOVIE_TAG, p.movieTagId)
                .putExtra(EXTRA_KODI_PATH, p.kodiPath)
                .putExtra(EXTRA_KODI_MEDIA, p.kodiMedia);
    }

    @Override
    protected String getActionBarTitle() {
        String name = getIntent().getStringExtra(EXTRA_NAME);
        return name != null ? name : "";
    }

    @Override
    protected Fragment createFragment() {
        PlaylistContentFragment fragment = new PlaylistContentFragment();
        fragment.setArguments(getIntent().getExtras());
        return fragment;
    }
}
