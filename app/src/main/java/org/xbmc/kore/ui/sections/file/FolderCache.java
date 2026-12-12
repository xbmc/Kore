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
import android.util.LruCache;
import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.xbmc.kore.ui.sections.file.MediaFileListFragment.FileLocation;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cache of Files folder listings, in memory and on disk (app cache dir, so Android may clear it), so big folders
 * show instantly. The Files list shows the cached listing first and refreshes it from Kodi (see Settings for
 * when). Only what Kodi returned for the folder is cached, not the ".." entry.
 */
public final class FolderCache {
    private FolderCache() { }

    private static final int MEMORY_ENTRIES = 40;
    private static final int DISK_ENTRIES = 300;
    private static final String DIR = "folders";

    private static final LruCache<String, List<FileLocation>> memory = new LruCache<>(MEMORY_ENTRIES);
    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final ObjectMapper mapper = new ObjectMapper();

    public interface Result {
        void onResult(@Nullable List<FileLocation> items);
    }

    /**
     * @param variant Anything that changes how items are built (e.g. the previews mode, which decides the art URLs)
     */
    public static String key(int hostId, String mediaType, String path, String variant) {
        return hostId + "|" + mediaType + "|" + variant + "|" + path;
    }

    /** Looks the folder up (memory, then disk off the main thread) and calls back on the main thread */
    public static void get(final Context context, final String key, final FileLocation parent, final Result result) {
        List<FileLocation> cached = memory.get(key);
        if (cached != null) {
            result.onResult(cached);
            return;
        }
        final File file = fileFor(context, key);
        io.execute(() -> {
            List<FileLocation> items = null;
            try {
                if (file.exists()) {
                    items = fromJson(mapper.readTree(file), parent);
                    // Touch it, so pruning keeps the folders that are actually used
                    //noinspection ResultOfMethodCallIgnored
                    file.setLastModified(System.currentTimeMillis());
                }
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            final List<FileLocation> loaded = items;
            if (loaded != null) memory.put(key, loaded);
            mainHandler.post(() -> result.onResult(loaded));
        });
    }

    public static void put(Context context, final String key, final List<FileLocation> items) {
        final List<FileLocation> copy = Collections.unmodifiableList(new ArrayList<>(items));
        memory.put(key, copy);
        final File file = fileFor(context, key);
        final File dir = file.getParentFile();
        io.execute(() -> {
            try {
                if (dir != null && !dir.exists()) //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                mapper.writeValue(file, toJson(copy));
                prune(dir);
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        });
    }

    public static void clear(Context context) {
        memory.evictAll();
        final File dir = new File(context.getCacheDir(), DIR);
        io.execute(() -> {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) //noinspection ResultOfMethodCallIgnored
                f.delete();
        });
    }

    /** Whether two listings show the same thing (so a refresh that changed nothing doesn't redraw the list) */
    public static boolean sameContent(@Nullable List<FileLocation> a, @Nullable List<FileLocation> b) {
        if (a == null || b == null || a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            FileLocation x = a.get(i), y = b.get(i);
            if (x.isDirectory != y.isDirectory || x.sizeBytes != y.sizeBytes ||
                !Objects.equals(x.file, y.file) || !Objects.equals(x.title, y.title) ||
                !Objects.equals(x.details, y.details) || !Objects.equals(x.sizeDuration, y.sizeDuration) ||
                !Objects.equals(x.artUrl, y.artUrl) || !Objects.equals(x.date, y.date) ||
                !Objects.equals(x.artist, y.artist) || !Objects.equals(x.album, y.album) ||
                !Objects.equals(x.rawTitle, y.rawTitle) || !Objects.equals(x.modifiedFull, y.modifiedFull) ||
                !Objects.equals(x.libraryType, y.libraryType) || x.libraryId != y.libraryId) {
                return false;
            }
        }
        return true;
    }

    private static File fileFor(Context context, String key) {
        return new File(new File(context.getCacheDir(), DIR), sha1(key) + ".json");
    }

    /** Keeps the most recently used DISK_ENTRIES folders */
    private static void prune(File dir) {
        File[] files = dir == null ? null : dir.listFiles();
        if (files == null || files.length <= DISK_ENTRIES) return;
        Arrays.sort(files, (f1, f2) -> Long.compare(f2.lastModified(), f1.lastModified()));
        for (int i = DISK_ENTRIES; i < files.length; i++) //noinspection ResultOfMethodCallIgnored
            files[i].delete();
    }

    private static ArrayNode toJson(List<FileLocation> items) {
        ArrayNode array = mapper.createArrayNode();
        for (FileLocation f : items) {
            ObjectNode o = array.addObject();
            o.put("title", f.title);
            o.put("file", f.file);
            o.put("dir", f.isDirectory);
            o.put("details", f.details);
            o.put("sizeDuration", f.sizeDuration);
            o.put("art", f.artUrl);
            o.put("date", f.date);
            o.put("rawTitle", f.rawTitle);
            o.put("artist", f.artist);
            o.put("album", f.album);
            o.put("size", f.sizeBytes);
            o.put("modified", f.modifiedFull);
            o.put("libType", f.libraryType);
            o.put("libId", f.libraryId);
        }
        return array;
    }

    private static List<FileLocation> fromJson(JsonNode array, FileLocation parent) {
        if (array == null || !array.isArray()) return null;
        List<FileLocation> items = new ArrayList<>(array.size());
        for (JsonNode o : array) {
            FileLocation f = new FileLocation(text(o, "title"), text(o, "file"), o.path("dir").asBoolean(false),
                                              parent, false, text(o, "details"), text(o, "sizeDuration"),
                                              text(o, "art"), text(o, "date"));
            f.rawTitle = text(o, "rawTitle");
            f.artist = text(o, "artist");
            f.album = text(o, "album");
            f.sizeBytes = o.path("size").asLong(0);
            f.modifiedFull = text(o, "modified");
            f.libraryType = text(o, "libType");
            f.libraryId = o.path("libId").asInt(-1);
            items.add(f);
        }
        return items;
    }

    private static String text(JsonNode o, String key) {
        JsonNode v = o.get(key);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static String sha1(String s) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
