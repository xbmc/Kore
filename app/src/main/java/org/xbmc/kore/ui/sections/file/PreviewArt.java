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

import org.xbmc.kore.Settings;
import org.xbmc.kore.utils.KodiImageUrl;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Which picture a video shows in lists. "Own picture" mode uses a picture made for that one video ("Song-thumb.jpg"
 * next to "Song.mkv", the way Kodi names local artwork) and a frame of the video when there's none, so videos that
 * only have a shared picture (an artist photo on every music video) don't all look the same. Pure Java, unit tested.
 */
public final class PreviewArt {
    private PreviewArt() { }

    /** Picture files that belong to one video, in order of preference (Kodi's local artwork names) */
    static final String[] OWN_SUFFIXES = {"-thumb.jpg", "-thumb.png", "-thumb.webp", "-landscape.jpg",
            "-landscape.png", "-poster.jpg", "-poster.png", ".jpg", ".png", ".webp"};

    /**
     * @param file The video's path
     * @param thumbnail What Kodi has as its picture (may be empty)
     * @param previews Settings.PREVIEWS_*
     */
    public static String forVideo(String file, String thumbnail, String previews) {
        boolean hasThumb = thumbnail != null && !thumbnail.isEmpty();
        if (Settings.PREVIEWS_OFF.equals(previews)) return thumbnail;
        boolean useFrame;
        if (Settings.PREVIEWS_ARTWORK.equals(previews)) useFrame = !hasThumb;
        else if (Settings.PREVIEWS_OWN.equals(previews)) useFrame = !hasThumb || !isOwnPicture(file, thumbnail);
        else useFrame = true;
        if (!useFrame) return thumbnail;
        String frame = KodiImageUrl.fromFile(file, KodiImageUrl.TYPE_VIDEO);
        return frame != null ? frame : thumbnail;
    }

    /** Whether Kodi's picture for the video was made for it alone (a frame of it, or "Video-thumb.jpg" next to it) */
    static boolean isOwnPicture(String videoFile, String thumbnail) {
        if (videoFile == null || thumbnail == null) return false;
        String path = thumbnail;
        if (path.startsWith("image://")) {
            path = path.substring("image://".length());
            if (path.endsWith("/")) path = path.substring(0, path.length() - 1);
            // A frame Kodi made of it
            if (path.startsWith("video@")) return true;
            path = decode(path);
        }
        String picture = lastSegment(path).toLowerCase(Locale.ROOT);
        String base = withoutExtension(lastSegment(videoFile)).toLowerCase(Locale.ROOT);
        if (base.isEmpty()) return false;
        return picture.startsWith(base + "-") || picture.startsWith(base + ".");
    }

    /**
     * Finds the video's own picture among the pictures in its folder
     * @param picturesByLowerPath Picture paths in the folder, keyed by their lower-case form
     * @return The picture's path, or null
     */
    public static String findOwn(String videoFile, Map<String, String> picturesByLowerPath) {
        if (videoFile == null || picturesByLowerPath.isEmpty()) return null;
        int dot = videoFile.lastIndexOf('.');
        int slash = Math.max(videoFile.lastIndexOf('/'), videoFile.lastIndexOf('\\'));
        String base = (dot > slash ? videoFile.substring(0, dot) : videoFile).toLowerCase(Locale.ROOT);
        for (String suffix : OWN_SUFFIXES) {
            String found = picturesByLowerPath.get(base + suffix);
            if (found != null) return found;
        }
        return null;
    }

    static String lastSegment(String path) {
        String p = path;
        while (p.endsWith("/") || p.endsWith("\\")) p = p.substring(0, p.length() - 1);
        int cut = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
        return cut >= 0 ? p.substring(cut + 1) : p;
    }

    static String withoutExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** Kodi's %xx encoding (UTF-8 bytes); "+" stays a "+" */
    static String decode(String s) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length());
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int hi = Character.digit(s.charAt(i + 1), 16), lo = Character.digit(s.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    out.write(hi * 16 + lo);
                    i += 3;
                    continue;
                }
            }
            int cp = s.codePointAt(i);
            byte[] bytes = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8);
            out.write(bytes, 0, bytes.length);
            i += Character.charCount(cp);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
