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
package org.xbmc.kore.utils;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.ImageView;

import org.xbmc.kore.host.HostManager;

/**
 * Loads artwork that may be on the phone (a folder image picked from the gallery, a file:// URL) or on Kodi
 * (everything else, fetched through Kodi's web server, like all other artwork)
 */
public final class ArtLoader {
    private ArtLoader() { }

    public static boolean isLocal(String url) {
        return url != null && url.startsWith("file:");
    }

    public static void load(Context context, HostManager hostManager, String url, String avatarText,
                            ImageView view, int width, int height) {
        // A list row is reused for other items: whatever picture was still on its way for the previous one must
        // not land on this one
        if (hostManager.getPicasso() != null) hostManager.getPicasso().cancelRequest(view);
        if (!isLocal(url)) {
            UIUtils.loadImageWithCharacterAvatar(context, hostManager, url, avatarText, view, width, height);
            return;
        }
        CharacterDrawable avatar = UIUtils.getCharacterAvatar(context, TextUtils.isEmpty(avatarText) ? "?" : avatarText);
        if (width > 0 && height > 0) {
            hostManager.getPicasso().load(Uri.parse(url)).placeholder(avatar).resize(width, height).centerCrop()
                       .into(view);
        } else {
            hostManager.getPicasso().load(Uri.parse(url)).placeholder(avatar).fit().centerCrop().into(view);
        }
    }

    /** A Kodi artwork value (image://..., http://..., a Kodi path), loaded through Kodi */
    public static void loadKodiArt(Context context, ImageView view, String art, int sizePx) {
        HostManager hostManager = HostManager.getInstance(context);
        if (TextUtils.isEmpty(art) || hostManager.getHostInfo() == null) {
            view.setImageDrawable(null);
            return;
        }
        // Kodi fetches (and caches) web images too, so the phone only ever talks to Kodi
        String url = KodiImageUrl.fromFile(art, KodiImageUrl.TYPE_PICTURE);
        hostManager.getPicasso().load(hostManager.getHostInfo().getImageUrl(url))
                   .resize(sizePx, sizePx).centerInside().into(view);
    }
}
