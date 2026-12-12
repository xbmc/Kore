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

import java.nio.charset.StandardCharsets;

/**
 * Builds Kodi "special" image URLs, which make Kodi generate artwork on request:
 * <ul>
 *     <li>{@code image://video@<path>/} - a frame extracted from a video file</li>
 *     <li>{@code image://music@<path>/} - the cover art embedded in a music file</li>
 *     <li>{@code image://<path>/} - the picture file itself (Kodi caches a resized copy)</li>
 * </ul>
 * The format matches Kodi's IMAGE_FILES::URLFromFile (xbmc/imagefiles/ImageFileURL.cpp), so Kodi's texture
 * cache entries are shared with what Kodi itself generates. The URL is then fetched through Kodi's web server
 * like any other artwork.
 */
public final class KodiImageUrl {
    private KodiImageUrl() { }

    public static final String TYPE_VIDEO = "video";
    public static final String TYPE_MUSIC = "music";
    public static final String TYPE_PICTURE = "";

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    /**
     * Picks the special image type for a file, from its mime type or, when that is unknown, from the
     * media type of the Files tab it was listed in.
     * @return One of the TYPE_ constants, or null if no preview can be generated
     */
    public static String typeFor(String mimeType, String filesMediaType) {
        if (mimeType != null && !mimeType.isEmpty()) {
            if (mimeType.startsWith("video/")) return TYPE_VIDEO;
            if (mimeType.startsWith("audio/")) return TYPE_MUSIC;
            if (mimeType.startsWith("image/")) return TYPE_PICTURE;
        }
        if ("video".equalsIgnoreCase(filesMediaType)) return TYPE_VIDEO;
        if ("music".equalsIgnoreCase(filesMediaType)) return TYPE_MUSIC;
        if ("pictures".equalsIgnoreCase(filesMediaType)) return TYPE_PICTURE;
        return null;
    }

    /**
     * @param filePath Kodi path of the file (as returned by Files.GetDirectory)
     * @param type One of the TYPE_ constants
     * @return The wrapped image URL, or null if it can't be built
     */
    public static String fromFile(String filePath, String type) {
        if (filePath == null || filePath.isEmpty() || type == null) return null;
        if (filePath.startsWith("image://")) return filePath;
        StringBuilder sb = new StringBuilder("image://");
        if (!type.isEmpty()) sb.append(type).append('@');
        sb.append(encode(filePath)).append('/');
        return sb.toString();
    }

    /**
     * Same rules as Kodi's URIUtils::URLEncode with the RFC1738 spec: ASCII letters, digits and "-._!()" are kept,
     * every other byte of the UTF-8 encoding becomes a lowercase %xx.
     */
    public static String encode(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(bytes.length * 3);
        for (byte b : bytes) {
            char c = (char) (b & 0xFF);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') ||
                c == '-' || c == '.' || c == '_' || c == '!' || c == '(' || c == ')') {
                sb.append(c);
            } else {
                sb.append('%').append(HEX[(c >> 4) & 0xF]).append(HEX[c & 0xF]);
            }
        }
        return sb.toString();
    }
}
