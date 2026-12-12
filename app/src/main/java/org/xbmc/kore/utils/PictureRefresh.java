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
import android.widget.Toast;
import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;

/**
 * "Refresh pictures": pictures are kept twice, by Kodi (its texture cache: the frames it made, the picture files it
 * read) and by the phone. Both keep a picture under its file name, so a replaced picture file, or a re-encoded video,
 * keeps showing the old one. This makes Kodi forget its copies for one folder and the phone forget all of its own.
 */
public final class PictureRefresh {
    private PictureRefresh() { }

    private static final Handler handler = new Handler(Looper.getMainLooper());

    /**
     * @param folder The folder whose pictures (and videos' frames) Kodi should make again, or null for just the
     *               phone's copies
     * @param done Called on the main thread once both are cleared
     */
    public static void refresh(final Context context, @Nullable String folder, final Runnable done) {
        final Context app = context.getApplicationContext();
        final HostManager hostManager = HostManager.getInstance(app);
        if (folder == null) {
            hostManager.clearPictureCaches(() -> {
                Toast.makeText(app, R.string.pictures_refreshed_phone, Toast.LENGTH_SHORT).show();
                done.run();
            });
            return;
        }
        // Kodi keeps a picture file under its path, and a frame under the video's path encoded in image://video@...
        ArrayNode or = GenericApiMethod.array();
        or.add(rule(folder));
        or.add(rule(KodiImageUrl.encode(folder)));
        ObjectNode filter = GenericApiMethod.object();
        filter.set("or", or);
        new GenericApiMethod("Textures.GetTextures").param("filter", filter).params("properties", "url")
                .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        JsonNode textures = result.path("textures");
                        final int total = textures.size();
                        if (total == 0) {
                            finish(0);
                            return;
                        }
                        final int[] left = {total};
                        for (JsonNode t : textures) {
                            new GenericApiMethod("Textures.RemoveTexture").param("textureid", t.path("textureid").asInt())
                                    .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                                        @Override
                                        public void onSuccess(JsonNode r) { if (--left[0] == 0) finish(total); }

                                        @Override
                                        public void onError(int errorCode, String description) {
                                            if (--left[0] == 0) finish(total);
                                        }
                                    }, handler);
                        }
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        Toast.makeText(app, app.getString(R.string.library_error, description), Toast.LENGTH_LONG).show();
                        finish(-1);
                    }

                    void finish(final int count) {
                        hostManager.clearPictureCaches(() -> {
                            if (count >= 0) {
                                Toast.makeText(app, app.getResources().getQuantityString(
                                        R.plurals.pictures_refreshed, count, count), Toast.LENGTH_SHORT).show();
                            }
                            done.run();
                        });
                    }
                }, handler);
    }

    private static ObjectNode rule(String value) {
        ObjectNode r = GenericApiMethod.object();
        r.put("field", "url");
        r.put("operator", "contains");
        r.put("value", value);
        return r;
    }
}
