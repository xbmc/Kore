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
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.annotation.Nullable;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.utils.ArtLoader;

import java.util.List;

/**
 * A playlist's picture: the one picked for it, or a 2x2 mosaic of its first items (one picture fills it all when
 * that's all there is), or a playlist symbol when it's empty
 */
public class PlaylistIconView extends FrameLayout {
    private final ImageView single;
    private final LinearLayout grid;
    private final ImageView[] cells = new ImageView[4];

    public PlaylistIconView(Context context) {
        this(context, null);
    }

    public PlaylistIconView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        single = new ImageView(context);
        single.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(single, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(context);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2; col++) {
                ImageView cell = new ImageView(context);
                cell.setScaleType(ImageView.ScaleType.CENTER_CROP);
                line.addView(cell, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
                cells[row * 2 + col] = cell;
            }
            grid.addView(line, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        }
        addView(grid, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    /**
     * @param custom The picture picked for this playlist (phone file or Kodi image URL), or null
     * @param art Pictures of its first items
     */
    public void show(@Nullable String custom, List<String> art) {
        HostManager hostManager = HostManager.getInstance(getContext());
        int size = getResources().getDimensionPixelSize(android.R.dimen.app_icon_size) * 2;
        for (ImageView cell : cells) hostManager.getPicasso().cancelRequest(cell);
        hostManager.getPicasso().cancelRequest(single);

        if (custom != null || art.size() == 1) {
            grid.setVisibility(GONE);
            single.setVisibility(VISIBLE);
            single.setImageTintList(null);
            single.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ArtLoader.load(getContext(), hostManager, custom != null ? custom : art.get(0), "", single, size, size);
            return;
        }
        if (art.isEmpty()) {
            grid.setVisibility(GONE);
            single.setVisibility(VISIBLE);
            single.setScaleType(ImageView.ScaleType.CENTER);
            single.setImageResource(R.drawable.ic_playlist_24);
            single.setImageTintList(ColorStateList.valueOf(resolveColor(R.attr.colorOnSurfaceVariant)));
            return;
        }
        single.setVisibility(GONE);
        grid.setVisibility(VISIBLE);
        for (int i = 0; i < 4; i++) {
            // 2 or 3 pictures: repeat from the start, so there are no holes
            String url = art.get(i % art.size());
            ArtLoader.load(getContext(), hostManager, url, "", cells[i], size / 2, size / 2);
        }
    }

    private int resolveColor(int attr) {
        TypedValue tv = new TypedValue();
        if (!getContext().getTheme().resolveAttribute(attr, tv, true)) return 0xFF808080;
        return tv.resourceId != 0 ? getContext().getColor(tv.resourceId) : tv.data;
    }
}
