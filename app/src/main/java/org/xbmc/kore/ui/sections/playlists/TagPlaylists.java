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
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.xbmc.kore.Settings;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.type.ListType;
import org.xbmc.kore.ui.sections.file.FolderArt;
import org.xbmc.kore.ui.sections.file.PreviewArt;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Kore's playlists, kept as tags in Kodi's video library ("Playlist: Kitchen evening"). Kodi's remote interface
 * can't write playlist files, but it can tag music videos and films, and tags are stored in Kodi's database (so
 * they survive restarts) and show in Kodi itself under Music videos / Movies > Tags.
 * <p>
 * Limits that come with it: only items in Kodi's library, music videos and films only (Kodi has no tags for songs
 * or episodes), no order of their own (they're sorted or shuffled), and a renamed or moved file is a new library
 * item without its tags.
 * <p>
 * Kodi only knows a tag once something carries it, so a new, still empty playlist is remembered here (per Kodi
 * host) until its first video is added.
 */
public final class TagPlaylists {
    private TagPlaylists() { }

    /** What marks a tag as a Kore playlist; kept in English so every device and Kodi show the same name */
    public static final String PREFIX = "Playlist: ";

    /** Created on first use, so the plain helpers below can be unit tested */
    private static final class Main {
        static final Handler HANDLER = new Handler(Looper.getMainLooper());
    }
    private static final String PREFS = "playlists";

    public static final class Playlist {
        public String name;
        /** Kodi's ids of the tag among music videos / films, -1 if no item of that kind is on it */
        public int musicVideoTagId = -1, movieTagId = -1;
        public int musicVideos, movies;
        /** Up to four pictures of its first items, for the icon */
        public final List<String> art = new ArrayList<>();
        /** Created in Kore, nothing on it yet */
        public boolean pending;
        /** A playlist file of Kodi's own (.m3u, smart playlist), read-only here */
        public String kodiPath;
        public String kodiMedia;

        public String tag() { return tagFor(name); }

        public boolean isKodiFile() { return kodiPath != null; }
    }

    public interface Done<T> {
        void onDone(@Nullable T result, @Nullable String error);
    }

    public static boolean isPlaylistTag(String tag) {
        return tag != null && tag.startsWith(PREFIX) && tag.length() > PREFIX.length();
    }

    public static String nameOf(String tag) {
        return isPlaylistTag(tag) ? tag.substring(PREFIX.length()) : tag;
    }

    public static String tagFor(String name) {
        return PREFIX + name.trim();
    }

    /** Kodi can only tag music videos and films */
    public static boolean supports(String libraryType) {
        return ListType.ItemBase.TYPE_MUSIC_VIDEO.equals(libraryType) || ListType.ItemBase.TYPE_MOVIE.equals(libraryType);
    }

    private static String typePrefix(String libraryType) {
        return ListType.ItemBase.TYPE_MOVIE.equals(libraryType) ? "Movie" : "MusicVideo";
    }

    private static String idKey(String libraryType) {
        return ListType.ItemBase.TYPE_MOVIE.equals(libraryType) ? "movieid" : "musicvideoid";
    }

    private static int hostId(Context context) {
        HostManager hm = HostManager.getInstance(context);
        return hm.getHostInfo() != null ? hm.getHostInfo().getId() : -1;
    }

    // ---- New, still empty playlists (Kodi doesn't keep a tag nothing carries) ----

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String pendingKey(Context context) {
        return "pending_" + hostId(context);
    }

    public static Set<String> pendingNames(Context context) {
        return new HashSet<>(prefs(context).getStringSet(pendingKey(context), Collections.emptySet()));
    }

    public static void addPending(Context context, String name) {
        Set<String> names = pendingNames(context);
        names.add(name.trim());
        prefs(context).edit().putStringSet(pendingKey(context), names).apply();
    }

    public static void removePending(Context context, String name) {
        Set<String> names = pendingNames(context);
        if (names.remove(name)) prefs(context).edit().putStringSet(pendingKey(context), names).apply();
    }

    // ---- Reading ----

    /**
     * All playlists: Kore's (tags) with item counts and icon pictures, the empty ones created here, and the
     * playlist files Kodi already has (read-only)
     */
    public static void loadAll(final Context context, final Done<List<Playlist>> done) {
        final Context app = context.getApplicationContext();
        final Map<String, Playlist> byName = new LinkedHashMap<>();
        final List<Playlist> kodiFiles = new ArrayList<>();
        final String previews = Settings.getFilePreviews(app);
        final int[] pending = {4};
        final String[] firstError = {null};

        final Runnable step = new Runnable() {
            @Override
            public void run() {
                if (--pending[0] > 0) return;
                // Then the counts and pictures of each tag playlist
                final List<Playlist> tagLists = new ArrayList<>(byName.values());
                final int[] left = {0};
                for (Playlist p : tagLists) {
                    if (p.musicVideoTagId > 0) left[0]++;
                    if (p.movieTagId > 0) left[0]++;
                }
                for (Playlist p : kodiFiles) left[0]++;
                final Runnable finish = () -> {
                    for (String name : pendingNames(app)) {
                        if (byName.containsKey(name)) {
                            removePending(app, name);
                            continue;
                        }
                        Playlist p = new Playlist();
                        p.name = name;
                        p.pending = true;
                        byName.put(name, p);
                    }
                    List<Playlist> all = new ArrayList<>(byName.values());
                    final Collator collator = Collator.getInstance(Locale.getDefault());
                    collator.setStrength(Collator.PRIMARY);
                    Collections.sort(all, (a, b) -> collator.compare(a.name, b.name));
                    Collections.sort(kodiFiles, (a, b) -> collator.compare(a.name, b.name));
                    all.addAll(kodiFiles);
                    done.onDone(all, all.isEmpty() ? firstError[0] : null);
                };
                if (left[0] == 0) {
                    finish.run();
                    return;
                }
                final Runnable oneDone = () -> {
                    if (--left[0] == 0) finish.run();
                };
                for (Playlist p : tagLists) {
                    if (p.musicVideoTagId > 0) peek(app, p, ListType.ItemBase.TYPE_MUSIC_VIDEO, previews, oneDone);
                    if (p.movieTagId > 0) peek(app, p, ListType.ItemBase.TYPE_MOVIE, previews, oneDone);
                }
                for (Playlist p : kodiFiles) peekKodiFile(app, p, previews, oneDone);
            }
        };

        for (final String type : new String[] {ListType.ItemBase.TYPE_MUSIC_VIDEO, ListType.ItemBase.TYPE_MOVIE}) {
            new GenericApiMethod("VideoLibrary.GetTags").param("type", type)
                    .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            for (JsonNode t : result.path("tags")) {
                                String tag = t.path("label").asText("");
                                if (!isPlaylistTag(tag)) continue;
                                String name = nameOf(tag);
                                Playlist p = byName.get(name);
                                if (p == null) {
                                    p = new Playlist();
                                    p.name = name;
                                    byName.put(name, p);
                                }
                                if (ListType.ItemBase.TYPE_MOVIE.equals(type)) p.movieTagId = t.path("tagid").asInt(-1);
                                else p.musicVideoTagId = t.path("tagid").asInt(-1);
                            }
                            step.run();
                        }

                        @Override
                        public void onError(int errorCode, String description) {
                            if (firstError[0] == null) firstError[0] = description;
                            step.run();
                        }
                    }, Main.HANDLER);
        }

        // Kodi's own playlist files
        for (final String media : new String[] {"video", "music"}) {
            final String folder = "special://profile/playlists/" + media + "/";
            new GenericApiMethod("Files.GetDirectory").param("directory", folder).param("media", media)
                    .params("properties", "file")
                    .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            for (JsonNode f : result.path("files")) {
                                String file = f.path("file").asText("");
                                if (file.isEmpty()) continue;
                                Playlist p = new Playlist();
                                p.name = f.path("label").asText(file);
                                p.kodiPath = file;
                                p.kodiMedia = media;
                                kodiFiles.add(p);
                            }
                            step.run();
                        }

                        @Override
                        public void onError(int errorCode, String description) {
                            // No such folder yet is normal
                            step.run();
                        }
                    }, Main.HANDLER);
        }
    }

    private static String pictureOf(JsonNode item, String previews) {
        String art = PreviewArt.forVideo(item.path("file").asText(""), item.path("thumbnail").asText(""), previews);
        return art == null ? "" : art;
    }

    private static ObjectNode tagFilter(String tag) {
        ObjectNode filter = GenericApiMethod.object();
        filter.put("field", "tag");
        filter.put("operator", "is");
        filter.put("value", tag);
        return filter;
    }

    private static ObjectNode limits(int end) {
        ObjectNode limits = GenericApiMethod.object();
        limits.put("start", 0);
        limits.put("end", end);
        return limits;
    }

    /** Count and first pictures of one kind of item on a tag playlist */
    private static void peek(Context app, final Playlist p, final String type, final String previews,
                             final Runnable done) {
        final boolean movie = ListType.ItemBase.TYPE_MOVIE.equals(type);
        new GenericApiMethod(movie ? "VideoLibrary.GetMovies" : "VideoLibrary.GetMusicVideos")
                .param("filter", tagFilter(p.tag())).param("limits", limits(4))
                .params("properties", "thumbnail", "file")
                .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        int total = result.path("limits").path("total").asInt(0);
                        if (movie) p.movies = total; else p.musicVideos = total;
                        for (JsonNode item : result.path(movie ? "movies" : "musicvideos")) {
                            // A picture picked for the file in Kore ("picture in lists") wins
                            String picked = FolderArt.get(app, hostId(app), item.path("file").asText(""));
                            String art = picked != null ? picked : pictureOf(item, previews);
                            if (!art.isEmpty() && p.art.size() < 4) p.art.add(art);
                        }
                        done.run();
                    }

                    @Override
                    public void onError(int errorCode, String description) { done.run(); }
                }, Main.HANDLER);
    }

    private static void peekKodiFile(Context app, final Playlist p, final String previews, final Runnable done) {
        new GenericApiMethod("Files.GetDirectory").param("directory", p.kodiPath).param("media", p.kodiMedia)
                .params("properties", "thumbnail", "file").param("limits", limits(4))
                .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        for (JsonNode item : result.path("files")) {
                            String art = "video".equals(p.kodiMedia) ? pictureOf(item, previews) :
                                         item.path("thumbnail").asText("");
                            if (!art.isEmpty() && p.art.size() < 4) p.art.add(art);
                        }
                        done.run();
                    }

                    @Override
                    public void onError(int errorCode, String description) { done.run(); }
                }, Main.HANDLER);
    }

    /** Names of all Kore playlists, the empty ones included, sorted */
    public static void names(final Context context, final Done<List<String>> done) {
        final Context app = context.getApplicationContext();
        final Set<String> names = new HashSet<>(pendingNames(app));
        final int[] left = {2};
        for (String type : new String[] {ListType.ItemBase.TYPE_MUSIC_VIDEO, ListType.ItemBase.TYPE_MOVIE}) {
            new GenericApiMethod("VideoLibrary.GetTags").param("type", type)
                    .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            for (JsonNode t : result.path("tags")) {
                                String tag = t.path("label").asText("");
                                if (isPlaylistTag(tag)) names.add(nameOf(tag));
                            }
                            finish();
                        }

                        @Override
                        public void onError(int errorCode, String description) { finish(); }

                        void finish() {
                            if (--left[0] > 0) return;
                            List<String> sorted = new ArrayList<>(names);
                            final Collator collator = Collator.getInstance(Locale.getDefault());
                            collator.setStrength(Collator.PRIMARY);
                            Collections.sort(sorted, (a, b) -> collator.compare(a, b));
                            done.onDone(sorted, null);
                        }
                    }, Main.HANDLER);
        }
    }

    // ---- Changing ----

    /** All tags of one library item (playlists and any others it has) */
    public static void itemTags(Context context, String libraryType, int id, final Done<List<String>> done) {
        final String resultKey = ListType.ItemBase.TYPE_MOVIE.equals(libraryType) ? "moviedetails" : "musicvideodetails";
        new GenericApiMethod("VideoLibrary.Get" + typePrefix(libraryType) + "Details").param(idKey(libraryType), id)
                .params("properties", "tag")
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        List<String> tags = new ArrayList<>();
                        for (JsonNode t : result.path(resultKey).path("tag")) tags.add(t.asText());
                        done.onDone(tags, null);
                    }

                    @Override
                    public void onError(int errorCode, String description) { done.onDone(null, description); }
                }, Main.HANDLER);
    }

    /** Replaces all tags of one library item (Kodi has no "add one tag", so keep the others when calling this) */
    public static void setItemTags(Context context, String libraryType, int id, List<String> tags,
                                   final Done<Void> done) {
        ArrayNode array = GenericApiMethod.array();
        for (String t : tags) array.add(t);
        new GenericApiMethod("VideoLibrary.Set" + typePrefix(libraryType) + "Details").param(idKey(libraryType), id)
                .param("tag", array)
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) { done.onDone(null, null); }

                    @Override
                    public void onError(int errorCode, String description) { done.onDone(null, description); }
                }, Main.HANDLER);
    }

    /**
     * The item's tags with its playlists set to exactly the given ones; other tags are kept
     */
    public static List<String> withPlaylists(List<String> current, Set<String> playlistNames) {
        List<String> tags = new ArrayList<>();
        for (String t : current) if (!isPlaylistTag(t)) tags.add(t);
        for (String name : playlistNames) tags.add(tagFor(name));
        return tags;
    }

    /** Takes one item off a playlist */
    public static void removeFrom(final Context context, final String libraryType, final int id, final String name,
                                  final Done<Void> done) {
        itemTags(context, libraryType, id, (tags, error) -> {
            if (tags == null) {
                done.onDone(null, error);
                return;
            }
            List<String> kept = new ArrayList<>();
            for (String t : tags) if (!t.equals(tagFor(name))) kept.add(t);
            setItemTags(context, libraryType, id, kept, done);
        });
    }

    /**
     * Renames a playlist (newName != null) or deletes it (newName == null): changes the tag on every item carrying
     * it, music videos and films
     */
    public static void renameOrDelete(final Context context, final Playlist playlist, @Nullable final String newName,
                                      final Done<Void> done) {
        final Context app = context.getApplicationContext();
        if (playlist.pending) {
            removePending(app, playlist.name);
            if (newName != null) addPending(app, newName);
            done.onDone(null, null);
            return;
        }
        final String oldTag = playlist.tag();
        final List<Object[]> items = new ArrayList<>();
        final int[] left = {2};
        final String[] error = {null};
        for (final String type : new String[] {ListType.ItemBase.TYPE_MUSIC_VIDEO, ListType.ItemBase.TYPE_MOVIE}) {
            final boolean movie = ListType.ItemBase.TYPE_MOVIE.equals(type);
            new GenericApiMethod(movie ? "VideoLibrary.GetMovies" : "VideoLibrary.GetMusicVideos")
                    .param("filter", tagFilter(oldTag)).params("properties", "tag")
                    .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            for (JsonNode item : result.path(movie ? "movies" : "musicvideos")) {
                                List<String> tags = new ArrayList<>();
                                for (JsonNode t : item.path("tag")) {
                                    String tag = t.asText();
                                    if (tag.equals(oldTag)) {
                                        if (newName != null) tags.add(tagFor(newName));
                                    } else {
                                        tags.add(tag);
                                    }
                                }
                                items.add(new Object[] {type, item.path(movie ? "movieid" : "musicvideoid").asInt(), tags});
                            }
                            next();
                        }

                        @Override
                        public void onError(int errorCode, String description) {
                            error[0] = description;
                            next();
                        }

                        void next() {
                            if (--left[0] > 0) return;
                            if (error[0] != null || items.isEmpty()) {
                                done.onDone(null, error[0]);
                                return;
                            }
                            final int[] writes = {items.size()};
                            final String[] writeError = {null};
                            for (Object[] it : items) {
                                @SuppressWarnings("unchecked")
                                List<String> tags = (List<String>) it[2];
                                setItemTags(app, (String) it[0], (Integer) it[1], tags, (r, e) -> {
                                    if (e != null) writeError[0] = e;
                                    if (--writes[0] == 0) done.onDone(null, writeError[0]);
                                });
                            }
                        }
                    }, Main.HANDLER);
        }
    }
}
