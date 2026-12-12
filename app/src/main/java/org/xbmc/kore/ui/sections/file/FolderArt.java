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
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.Nullable;

import org.xbmc.kore.utils.ArtLoader;
import org.xbmc.kore.utils.KodiImageUrl;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kore's own pictures for folders, and for files (a per-file choice of the picture lists show), per Kodi host
 * and path. Kodi's JSON-RPC can't write files or set art on
 * plain folders, so these only show in Kore. A picture from the phone is copied (downscaled) into the app's
 * storage; a picture from Kodi's files is kept as a Kodi image URL.
 */
public final class FolderArt {
    private FolderArt() { }

    private static final String PREFS = "folder_art";
    private static final String DIR = "folder_art";
    private static final int MAX_SIZE = 1024;

    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static Map<String, String> cache;

    public interface Done {
        void onDone(boolean ok);
    }

    private static String key(int hostId, String path) {
        return hostId + "|" + path;
    }

    private static synchronized Map<String, String> all(Context context) {
        if (cache == null) {
            cache = new HashMap<>();
            for (Map.Entry<String, ?> e : prefs(context).getAll().entrySet()) {
                if (e.getValue() instanceof String) cache.put(e.getKey(), (String) e.getValue());
            }
        }
        return cache;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The folder's image URL (file:// on the phone, or a Kodi image URL), null if none was set */
    @Nullable
    public static String get(Context context, int hostId, @Nullable String path) {
        if (path == null) return null;
        return all(context).get(key(hostId, path));
    }

    /** Uses a ready picture URL (a Kodi image URL, e.g. a frame of the video or library artwork) */
    public static void setUrl(Context context, int hostId, String path, String url) {
        put(context, hostId, path, url);
    }

    /** Uses a picture from Kodi's files */
    public static void setKodiImage(Context context, int hostId, String path, String kodiImagePath) {
        put(context, hostId, path, KodiImageUrl.fromFile(kodiImagePath, KodiImageUrl.TYPE_PICTURE));
    }

    /** Uses a picture from the phone: copies a downscaled JPEG into the app's storage (off the main thread) */
    public static void setPhoneImage(Context context, final int hostId, final String path, final Uri source,
                                     final Done done) {
        final Context app = context.getApplicationContext();
        io.execute(() -> {
            boolean ok = false;
            try {
                Bitmap bitmap = decode(app, source);
                if (bitmap != null) {
                    File dir = new File(app.getFilesDir(), DIR);
                    if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
                        dir.mkdirs();
                    // A new name each time, so Picasso's cache doesn't keep showing the old picture
                    File file = new File(dir, sha1(key(hostId, path)) + "-" + System.currentTimeMillis() + ".jpg");
                    try (OutputStream out = new FileOutputStream(file)) {
                        ok = bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
                    }
                    if (ok) {
                        final String url = Uri.fromFile(file).toString();
                        mainHandler.post(() -> put(app, hostId, path, url));
                    } else {
                        //noinspection ResultOfMethodCallIgnored
                        file.delete();
                    }
                }
            } catch (Exception | OutOfMemoryError e) {
                ok = false;
            }
            final boolean result = ok;
            mainHandler.post(() -> done.onDone(result));
        });
    }

    /** Moves a picture to another key (e.g. a renamed playlist), keeping its file */
    public static void move(Context context, int hostId, String fromPath, String toPath) {
        String from = key(hostId, fromPath), to = key(hostId, toPath);
        String url;
        synchronized (FolderArt.class) {
            url = all(context).remove(from);
            if (url != null) all(context).put(to, url);
        }
        if (url == null) return;
        prefs(context).edit().remove(from).putString(to, url).apply();
    }

    public static void remove(Context context, int hostId, String path) {
        put(context, hostId, path, null);
    }

    private static void put(Context context, int hostId, String path, @Nullable String url) {
        String k = key(hostId, path);
        String old;
        synchronized (FolderArt.class) {
            old = url == null ? all(context).remove(k) : all(context).put(k, url);
        }
        if (url == null) prefs(context).edit().remove(k).apply();
        else prefs(context).edit().putString(k, url).apply();
        if (ArtLoader.isLocal(old) && !old.equals(url)) {
            final File oldFile = new File(Uri.parse(old).getPath());
            io.execute(() -> {
                //noinspection ResultOfMethodCallIgnored
                oldFile.delete();
            });
        }
    }

    @Nullable
    private static Bitmap decode(Context context, Uri source) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Applies the photo's rotation, and downscales while decoding
            ImageDecoder.Source src = ImageDecoder.createSource(context.getContentResolver(), source);
            return ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                float scale = Math.min(1f, (float) MAX_SIZE / Math.max(w, h));
                decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(source)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIZE) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        try (InputStream in = context.getContentResolver().openInputStream(source)) {
            return BitmapFactory.decodeStream(in, null, options);
        }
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
