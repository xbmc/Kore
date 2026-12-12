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
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Toast;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.ApiList;
import org.xbmc.kore.jsonrpc.method.Favourites;
import org.xbmc.kore.jsonrpc.type.FavouriteType;

/**
 * Kodi favourites for media files. Kodi's Favourites.AddFavourite toggles, so callers check first
 * (when their menu opens) and label the action Add or Remove accordingly.
 */
public final class MediaFavourites {
    private MediaFavourites() { }

    public interface Result {
        void onResult(boolean isFavourite);
    }

    /** Calls back with whether the path is one of Kodi's favourites (false on errors) */
    public static void isFavourite(Context context, final String path, final Result result) {
        if (TextUtils.isEmpty(path)) {
            result.onResult(false);
            return;
        }
        new Favourites.GetFavourites().execute(HostManager.getInstance(context).getConnection(),
                new ApiCallback<ApiList<FavouriteType.DetailsFavourite>>() {
            @Override
            public void onSuccess(ApiList<FavouriteType.DetailsFavourite> list) {
                for (FavouriteType.DetailsFavourite favourite : list.items) {
                    if (path.equals(favourite.path)) {
                        result.onResult(true);
                        return;
                    }
                }
                result.onResult(false);
            }

            @Override
            public void onError(int errorCode, String description) {
                result.onResult(false);
            }
        }, new Handler(Looper.getMainLooper()));
    }

    /** Adds or removes (Kodi toggles) and shows a short confirmation */
    public static void toggle(Context context, String title, String path, String thumbnail, final boolean wasFavourite) {
        if (TextUtils.isEmpty(path)) return;
        final Context appContext = context.getApplicationContext();
        new Favourites.AddFavourite(title, path, thumbnail)
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<String>() {
            @Override
            public void onSuccess(String result) {
                Toast.makeText(appContext, wasFavourite ? R.string.favourite_removed : R.string.favourite_added,
                               Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(int errorCode, String description) {
                Toast.makeText(appContext, R.string.favourite_failed, Toast.LENGTH_SHORT).show();
            }
        }, new Handler(Looper.getMainLooper()));
    }
}
