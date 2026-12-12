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
package org.xbmc.kore.ui.sections.file;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import com.fasterxml.jackson.databind.JsonNode;

import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.ui.sections.file.MediaFileListFragment.FileLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pictures for the artist folders of Kodi's music video library (videodb://musicvideos/artists/). Kodi's video
 * library only has artist pictures when a music video scraper provided them, so most artists have none. In order:
 * <ol>
 *     <li>Kodi's own picture of the artist in the video library (kept if there is one)</li>
 *     <li>the artist's picture from Kodi's music library</li>
 *     <li>the artwork (or a frame) of one of the artist's music videos</li>
 * </ol>
 * Both lists are fetched with one call each and kept for a while, per Kodi host.
 */
public final class MusicVideoArtistArt {
    private MusicVideoArtistArt() { }

    private static final String ARTISTS = "videodb://musicvideos/artists/";
    private static final long KEEP_MS = 10 * 60 * 1000;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static Map<String, String> fromMusicLibrary;
    private static Map<String, String> fromVideos;
    private static int loadedHost = Integer.MIN_VALUE;
    private static String loadedPreviews;
    private static long loadedAt;

    /** Whether a listing of this folder may hold music video artists */
    public static boolean appliesTo(String folder) {
        return folder != null && folder.startsWith(ARTISTS);
    }

    /**
     * Fills in pictures for artist folders that have none, then calls done on the main thread
     * @param previews Settings previews mode, for the video fallback (frame or the video's artwork)
     */
    public static void fill(Context context, final List<FileLocation> items, final String previews,
                            final Runnable done) {
        HostManager hostManager = HostManager.getInstance(context);
        final int host = hostManager.getHostInfo() != null ? hostManager.getHostInfo().getId() : -1;
        if (fromMusicLibrary != null && host == loadedHost && TextUtils.equals(previews, loadedPreviews) &&
            SystemClock.elapsedRealtime() - loadedAt < KEEP_MS) {
            apply(items);
            done.run();
            return;
        }

        final Map<String, String> music = new HashMap<>();
        final Map<String, String> videos = new HashMap<>();
        final int[] pending = {2};
        final Runnable oneDone = () -> {
            if (--pending[0] > 0) return;
            fromMusicLibrary = music;
            fromVideos = videos;
            loadedHost = host;
            loadedPreviews = previews;
            loadedAt = SystemClock.elapsedRealtime();
            apply(items);
            done.run();
        };

        new GenericApiMethod("AudioLibrary.GetArtists").param("albumartistsonly", false)
                .params("properties", "thumbnail", "fanart")
                .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        for (JsonNode a : result.path("artists")) {
                            String art = firstNonEmpty(a.path("thumbnail").asText(""), a.path("fanart").asText(""));
                            if (!art.isEmpty()) putIfAbsent(music, a.path("artist").asText(a.path("label").asText("")), art);
                        }
                        oneDone.run();
                    }

                    @Override
                    public void onError(int errorCode, String description) { oneDone.run(); }
                }, handler);

        new GenericApiMethod("VideoLibrary.GetMusicVideos").params("properties", "artist", "thumbnail", "file")
                .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        for (JsonNode v : result.path("musicvideos")) {
                            String thumb = v.path("thumbnail").asText("");
                            String file = v.path("file").asText("");
                            String art = firstNonEmpty(PreviewArt.forVideo(file, thumb, previews), "");
                            if (art.isEmpty()) continue;
                            for (JsonNode artist : v.path("artist")) putIfAbsent(videos, artist.asText(""), art);
                        }
                        oneDone.run();
                    }

                    @Override
                    public void onError(int errorCode, String description) { oneDone.run(); }
                }, handler);
    }

    private static void apply(List<FileLocation> items) {
        for (FileLocation f : items) {
            if (!f.isDirectory || !TextUtils.isEmpty(f.artUrl) || f.title == null) continue;
            String key = key(f.title);
            if (key.isEmpty()) continue;
            String art = fromMusicLibrary.get(key);
            if (art == null) art = fromVideos.get(key);
            if (art != null) f.artUrl = art;
        }
    }

    /** "Alissa White-Gluz" and "alissa white gluz" are the same artist here */
    static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static void putIfAbsent(Map<String, String> map, String name, String art) {
        String key = key(name);
        if (!key.isEmpty() && !map.containsKey(key)) map.put(key, art);
    }

    private static String firstNonEmpty(String a, String b) {
        return a != null && !a.isEmpty() ? a : (b == null ? "" : b);
    }
}
